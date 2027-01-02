package ru.moyapraktika.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLException

data class MPSession(
    val accessToken: String,
    val userId: String,
    val email: String,
    val role: String,
    val displayName: String,
    val refreshToken: String?,
    val expiresAtEpochSeconds: Long
)
data class MPStudent(val id: String, val displayName: String, val notes: String, val login: String? = null)
data class MPAssignment(
    val id: String,
    val studentId: String,
    val studentName: String,
    val title: String,
    val description: String,
    val createdAt: String,
    val dueDate: String?,
    val completed: Boolean,
    val completedAt: String? = null
)
data class MPVideoComment(val body: String, val createdAt: String)
data class MPReportFrame(val file: File, val capturedAtSeconds: Int)
data class MPPracticeReport(val id: String, val mode: String, val audioPath: String, val durationSeconds: Int, val framePaths: List<String>)
data class MPVideo(
    val id: String,
    val studentName: String,
    val storagePath: String,
    val createdAt: String,
    val durationSeconds: Int,
    val comments: List<MPVideoComment>
)

class SupabaseHttpException(
    val statusCode: Int,
    val errorCode: String?,
    override val message: String
) : IOException(message)

class SessionExpiredException(
    override val message: String = "Сессия истекла. Войдите снова."
) : IOException(message)

object MPSupabase {
    private const val PREFS = "moya_praktika_auth"
    private const val BASE = SupabaseConfig.PROJECT_URL
    private const val KEY = SupabaseConfig.PUBLISHABLE_KEY
    private const val REFRESH_SKEW_SECONDS = 60L
    private val refreshMutex = Mutex()
    private val sessionLock = Any()
    private val writeTimeoutScheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "supabase-write-timeouts").apply { isDaemon = true }
    }

    @Volatile
    private var applicationContext: Context? = null

    @Volatile
    private var sessionExpiredListener: ((String, String) -> Unit)? = null

    fun setSessionExpiredListener(listener: ((String, String) -> Unit)?) {
        sessionExpiredListener = listener
    }

    suspend fun checkConnection(): Result<Unit> = runCatching {
        request("GET", "/rest/v1/profiles?select=id&limit=1")
        Unit
    }

    fun savedSession(context: Context): MPSession? {
        applicationContext = context.applicationContext
        return readSavedSession(context)
    }

    private fun readSavedSession(context: Context): MPSession? {
        return synchronized(sessionLock) {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val token = p.getString("token", null) ?: return@synchronized null
            val uid = p.getString("uid", null) ?: return@synchronized null
            MPSession(
                token,
                uid,
                p.getString("email", "") ?: "",
                p.getString("role", "") ?: "",
                p.getString("name", "") ?: "",
                p.getString("refresh_token", null),
                p.getLong("expires_at", 0L)
            )
        }
    }

    fun saveSession(context: Context, s: MPSession) {
        applicationContext = context.applicationContext
        synchronized(sessionLock) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("token", s.accessToken).putString("uid", s.userId).putString("email", s.email)
                .putString("role", s.role).putString("name", s.displayName)
                .putString("refresh_token", s.refreshToken).putLong("expires_at", s.expiresAtEpochSeconds).apply()
        }
    }

    fun clearSession(context: Context) {
        applicationContext = context.applicationContext
        synchronized(sessionLock) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    private fun clearSessionIfCurrent(context: Context, expected: MPSession) {
        synchronized(sessionLock) {
            val current = readSavedSession(context) ?: return
            if (current.userId == expected.userId && current.refreshToken == expected.refreshToken) {
                clearSession(context)
            }
        }
    }

    suspend fun signIn(context: Context, email: String, password: String): MPSession = withContext(Dispatchers.IO) {
        applicationContext = context.applicationContext
        val auth = request("POST", "/auth/v1/token?grant_type=password",
            JSONObject().put("email", email.trim()).put("password", password), token = null).getJSONObject(0)
        val uid = auth.getJSONObject("user").getString("id")
        val token = auth.getString("access_token")
        val profile = request("GET", "/rest/v1/profiles?id=eq.$uid&select=role,display_name", token = token)
        if (profile.length() == 0) error("Для аккаунта не создан профиль. Обратитесь к преподавателю.")
        val p = profile.getJSONObject(0)
        val session = MPSession(
            token,
            uid,
            email.trim(),
            p.getString("role"),
            p.optString("display_name"),
            auth.optString("refresh_token").takeIf(String::isNotBlank),
            System.currentTimeMillis() / 1000 + auth.optLong("expires_in", 3600)
        )
        saveSession(context, session)
        session
    }

    suspend fun refreshSession(
        context: Context,
        session: MPSession,
        force: Boolean = false
    ): MPSession = withContext(Dispatchers.IO) {
        applicationContext = context.applicationContext
        refreshMutex.withLock {
            val current = readSavedSession(context)
                ?: throw SessionExpiredException()
            if (current.userId != session.userId) throw SessionExpiredException()
            if (current.accessToken != session.accessToken) return@withLock current

            val now = System.currentTimeMillis() / 1000
            if (!force && current.expiresAtEpochSeconds > now + REFRESH_SKEW_SECONDS) {
                return@withLock current
            }

            val refreshToken = current.refreshToken
                ?: expireSession(context, current, "Не удалось обновить сессию. Войдите снова.")
            val auth = try {
                request(
                    "POST",
                    "/auth/v1/token?grant_type=refresh_token",
                    JSONObject().put("refresh_token", refreshToken),
                    token = null
                ).getJSONObject(0)
            } catch (failure: SupabaseHttpException) {
                if (failure.isRejectedRefreshToken()) {
                    expireSession(context, current, "Сессия истекла или была отозвана. Войдите снова.")
                }
                throw failure
            }

            val accessToken = auth.optString("access_token")
            val rotatedRefreshToken = auth.optString("refresh_token")
            val expiresIn = auth.optLong("expires_in", 0L)
            val responseUserId = auth.optJSONObject("user")?.optString("id")
            if (
                accessToken.isBlank() || rotatedRefreshToken.isBlank() || expiresIn <= 0 ||
                (!responseUserId.isNullOrBlank() && responseUserId != current.userId)
            ) {
                expireSession(context, current, "Сервер вернул некорректную сессию. Войдите снова.")
            }
            val refreshed = current.copy(
                accessToken = accessToken,
                refreshToken = rotatedRefreshToken,
                expiresAtEpochSeconds = now + expiresIn
            )
            synchronized(sessionLock) {
                val latest = readSavedSession(context)
                if (
                    latest == null || latest.userId != current.userId ||
                    latest.refreshToken != refreshToken
                ) {
                    throw SessionExpiredException()
                }
                saveSession(context, refreshed)
            }
            refreshed
        }
    }

    private fun expireSession(context: Context, session: MPSession, message: String): Nothing {
        clearSessionIfCurrent(context, session)
        sessionExpiredListener?.invoke(session.userId, message)
        throw SessionExpiredException(message)
    }

    private fun SupabaseHttpException.isRejectedRefreshToken(): Boolean {
        val code = errorCode.orEmpty().lowercase()
        val text = message.lowercase()
        return statusCode in 400..401 && (
            code.contains("refresh") || code == "invalid_grant" ||
                text.contains("invalid refresh token") || text.contains("refresh token not found")
            )
    }

    private suspend fun sessionForRequest(session: MPSession): MPSession {
        val context = applicationContext ?: throw SessionExpiredException()
        val current = readSavedSession(context)
        if (current == null || current.userId != session.userId) {
            throw SessionExpiredException()
        }
        val now = System.currentTimeMillis() / 1000
        return if (current.expiresAtEpochSeconds <= now + REFRESH_SKEW_SECONDS) {
            refreshSession(context, current)
        } else {
            current
        }
    }

    suspend fun students(s: MPSession): List<MPStudent> = withContext(Dispatchers.IO) {
        val arr = request("GET", "/functions/v1/list-students", session = s)
        (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let { MPStudent(it.getString("id"), it.getString("display_name"), it.optString("notes"), it.optString("login").takeIf(String::isNotBlank)) }
        }
    }

    suspend fun createStudent(s: MPSession, name: String, notes: String, login: String = "", password: String = ""): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("display_name", name).put("notes", notes)
        if (login.isNotBlank()) body.put("login", login)
        if (password.isNotBlank()) body.put("password", password)
        request("POST", "/functions/v1/create-student", body, session = s).getJSONObject(0)
    }

    suspend fun deleteStudent(s: MPSession, studentId: String) = withContext(Dispatchers.IO) {
        request("POST", "/functions/v1/delete-student", JSONObject().put("student_id", studentId), session = s)
    }

    suspend fun updateStudent(
        s: MPSession,
        studentId: String,
        name: String,
        notes: String,
        login: String,
        password: String,
        issueNewPassword: Boolean = false
    ): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("student_id", studentId).put("display_name", name).put("notes", notes)
        if (login.isNotBlank()) body.put("login", login)
        if (password.isNotBlank()) body.put("password", password)
        if (issueNewPassword) body.put("issue_new_password", true)
        request("POST", "/functions/v1/update-student", body, session = s).getJSONObject(0)
    }

    suspend fun assignments(s: MPSession): List<MPAssignment> = withContext(Dispatchers.IO) {
        // Fetch assignments and completion rows separately. The completion table uses
        // a composite foreign key (assignment_id, student_id), so relying on a nested
        // PostgREST embed can make the completion state disappear from the card.
        val query = if (s.role == "teacher")
            "/rest/v1/assignments?select=id,student_id,title,description,created_at,due_date,students(display_name)&teacher_id=eq.${s.userId}&is_active=eq.true&order=created_at.desc"
        else
            "/rest/v1/assignments?select=id,student_id,title,description,created_at,due_date,students(display_name)&is_active=eq.true&order=created_at.desc"
        val arr = request("GET", query, session = s)

        // RLS limits these rows to students the signed-in user is allowed to access.
        val completionRows = request(
            "GET",
            "/rest/v1/assignment_completions?select=assignment_id,student_id,completed_at",
            session = s
        )
        val completedAtByKey = HashMap<String, String?>()
        for (i in 0 until completionRows.length()) {
            val row = completionRows.getJSONObject(i)
            val key = "${row.getString("assignment_id")}:${row.getString("student_id")}"
            completedAtByKey[key] = row.optString("completed_at").takeIf { it.isNotBlank() }
        }

        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val st = o.optJSONObject("students")
            val assignmentId = o.getString("id")
            val studentId = o.getString("student_id")
            MPAssignment(
                assignmentId, studentId, st?.optString("display_name") ?: "",
                o.getString("title"), o.optString("description"), o.optString("created_at"),
                o.optString("due_date").takeIf { it.isNotBlank() },
                "${assignmentId}:${studentId}" in completedAtByKey,
                completedAtByKey["${assignmentId}:${studentId}"]
            )
        }
    }

    suspend fun createAssignment(s: MPSession, studentId: String, title: String, description: String, dueDate: String?) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("teacher_id", s.userId).put("student_id", studentId).put("title", title).put("description", description)
        if (!dueDate.isNullOrBlank()) body.put("due_date", dueDate)
        request("POST", "/rest/v1/assignments", body, session = s, prefer = "return=representation")
    }

    suspend fun updateAssignment(s: MPSession, assignmentId: String, title: String, description: String, dueDate: String?) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("title", title).put("description", description)
            .put("due_date", dueDate?.takeIf { it.isNotBlank() }?.let { it } ?: JSONObject.NULL)
        request("PATCH", "/rest/v1/assignments?id=eq.$assignmentId", body, session = s)
    }

    suspend fun deleteAssignment(s: MPSession, assignmentId: String) = withContext(Dispatchers.IO) {
        request("DELETE", "/rest/v1/assignments?id=eq.$assignmentId", session = s)
    }

    suspend fun completeAssignment(s: MPSession, assignmentId: String, studentId: String, completed: Boolean) = withContext(Dispatchers.IO) {
        val filter = "/rest/v1/assignment_completions?select=assignment_id&assignment_id=eq.$assignmentId&student_id=eq.$studentId"
        if (completed) {
            // Check first instead of relying on a conflict target: existing Supabase projects
            // may still have the older single-column primary key from an earlier migration.
            val existing = request("GET", filter, session = s)
            if (existing.length() == 0) {
                val body = JSONObject().put("assignment_id", assignmentId).put("student_id", studentId)
                try {
                    request("POST", "/rest/v1/assignment_completions", body, session = s, prefer = "return=minimal")
                } catch (failure: Exception) {
                    // A concurrent completion may have inserted the row after our GET.
                    val confirmed = request("GET", filter, session = s)
                    if (confirmed.length() == 0) throw failure
                }
                // Do not report success until the completion is visible through the same
                // query used by the assignment list.
                val verified = request("GET", filter, session = s)
                if (verified.length() == 0) {
                    error("Сервер не подтвердил выполнение задания. Проверьте подключение и повторите попытку.")
                }
            }
        } else {
            request("DELETE", "/rest/v1/assignment_completions?assignment_id=eq.$assignmentId&student_id=eq.$studentId", session = s)
        }
    }

    suspend fun uploadVideo(s: MPSession, file: File, assignmentId: String?, durationSeconds: Int): MPVideo = withContext(Dispatchers.IO) {
        require(file.isFile && file.length() > 0) { "Видеофайл не найден или пуст." }
        require(file.length() <= MAX_VIDEO_BYTES) { "Видео превышает лимит хранения 500 МБ." }
        require(durationSeconds >= 0) { "Длительность видео указана неверно." }

        val studentRows = request(
            "GET",
            "/rest/v1/students?select=id,display_name&user_id=eq.${s.userId}&is_active=eq.true",
            session = s
        )
        if (studentRows.length() != 1) error("Не удалось определить аккаунт ученика.")
        val student = studentRows.getJSONObject(0)
        val studentId = student.getString("id")
        val studentName = student.optString("display_name")
        val path = "$studentId/${UUID.randomUUID()}.mp4"
        var stored = false
        var sessionId: String? = null
        try {
            stored = true
            storageRequest("POST", path, s, file)

            val sessionBody = JSONObject().put("student_id", studentId).put("duration_seconds", durationSeconds)
            if (!assignmentId.isNullOrBlank()) sessionBody.put("assignment_id", assignmentId)
            val session = request(
                "POST",
                "/rest/v1/practice_sessions",
                sessionBody,
                session = s,
                prefer = "return=representation"
            ).getJSONObject(0)
            sessionId = session.getString("id")

            val videoBody = JSONObject()
                .put("session_id", sessionId)
                .put("student_id", studentId)
                .put("storage_path", path)
            val video = request(
                "POST",
                "/rest/v1/video_assets",
                videoBody,
                session = s,
                prefer = "return=representation"
            ).getJSONObject(0)
            MPVideo(video.getString("id"), studentName, path, video.optString("created_at"), durationSeconds, emptyList())
        } catch (failure: Exception) {
            val cleanupFailures = mutableListOf<String>()
            if (sessionId != null) {
                try {
                    request("DELETE", "/rest/v1/practice_sessions?id=eq.$sessionId", session = s)
                } catch (cleanupError: Exception) {
                    cleanupFailures += "Не удалось удалить запись занятия: ${cleanupError.message ?: "ошибка"}"
                }
            }
            if (stored) {
                try {
                    storageRequest("DELETE", path, s)
                } catch (cleanupError: Exception) {
                    cleanupFailures += "Не удалось удалить загруженный файл: ${cleanupError.message ?: "ошибка"}"
                }
            }
            val message = failure.message ?: "Не удалось отправить видео."
            error(if (cleanupFailures.isEmpty()) message else "$message ${cleanupFailures.joinToString(" ")}")
        }
    }

    suspend fun uploadPracticeReport(
        s: MPSession,
        audioFile: File,
        frames: List<MPReportFrame>,
        assignmentId: String?,
        durationSeconds: Int,
        startedAtMillis: Long,
        studentComment: String,
        existingSessionId: String?
    ): MPPracticeReport = withContext(Dispatchers.IO) {
        require(audioFile.isFile && audioFile.length() > 0) { "Аудиозапись не найдена или пуста." }
        require(durationSeconds >= 0) { "Длительность указана неверно." }
        val studentRows = request("GET", "/rest/v1/students?select=id&user_id=eq.${s.userId}&is_active=eq.true", session = s)
        if (studentRows.length() != 1) error("Не удалось определить аккаунт ученика.")
        val studentId = studentRows.getJSONObject(0).getString("id")
        val prefix = "$studentId/reports/${UUID.randomUUID()}"
        val audioPath = "$prefix/audio.m4a"
        val uploaded = mutableListOf<String>()
        var sessionId: String? = null
        try {
            storageRequest("POST", audioPath, s, audioFile, "audio/mp4")
            uploaded += audioPath
            sessionId = existingSessionId ?: createPracticeSession(
                s, durationSeconds, startedAtMillis, assignmentId
            )
            val report = request(
                "POST", "/rest/v1/practice_reports",
                JSONObject().put("session_id", sessionId).put("student_id", studentId)
                    .put("report_mode", if (frames.isEmpty()) "audio" else "audio_photos")
                    .put("audio_storage_path", audioPath).put("duration_seconds", durationSeconds)
                    .put("student_comment", studentComment.trim().takeIf { it.isNotBlank() } ?: JSONObject.NULL),
                    session = s,
                    prefer = "return=representation"
            ).getJSONObject(0)
            val reportId = report.getString("id")
            val framePaths = mutableListOf<String>()
            frames.forEachIndexed { index, frame ->
                require(frame.file.isFile && frame.file.length() > 0) { "Не найден фотокадр №${index + 1}." }
                val path = "$prefix/frame_${index + 1}.jpg"
                storageRequest("POST", path, s, frame.file, "image/jpeg")
                uploaded += path
                request("POST", "/rest/v1/practice_report_frames",
                    JSONObject().put("report_id", reportId).put("storage_path", path)
                        .put("captured_at_seconds", frame.capturedAtSeconds),
                    session = s)
                framePaths += path
            }
            MPPracticeReport(reportId, if (frames.isEmpty()) "audio" else "audio_photos", audioPath, durationSeconds, framePaths)
        } catch (failure: Exception) {
            val cleanupFailures = mutableListOf<String>()
            uploaded.forEach { path ->
                try {
                    storageRequest("DELETE", path, s)
                } catch (cleanupError: Exception) {
                    cleanupFailures += "Не удалось удалить загруженный файл: ${cleanupError.message ?: "ошибка"}"
                }
            }
            // Keep the practice session even if report upload fails: it is the source of practice statistics.
            if (cleanupFailures.isEmpty()) throw failure
            throw IOException(
                "${failure.message ?: "Не удалось отправить отчёт."} ${cleanupFailures.joinToString(" ")}",
                failure
            )
        }
    }

    suspend fun practiceSessions(s: MPSession): JSONArray = withContext(Dispatchers.IO) {
        request("GET", "/rest/v1/practice_sessions?select=id,student_id,started_at,duration_seconds&order=started_at.desc", session = s)
    }

    suspend fun practiceStatisticsResets(s: MPSession): JSONArray = withContext(Dispatchers.IO) {
        request("GET", "/rest/v1/practice_statistics_resets?select=student_id,reset_at", session = s)
    }

    suspend fun currentStudentId(s: MPSession): String = withContext(Dispatchers.IO) {
        val rows = request("GET", "/rest/v1/students?select=id&user_id=eq.${s.userId}&is_active=eq.true", session = s)
        if (rows.length() != 1) error("Не удалось определить аккаунт ученика.")
        rows.getJSONObject(0).getString("id")
    }

    suspend fun createPracticeSession(s: MPSession, durationSeconds: Int, startedAtMillis: Long, assignmentId: String?): String = withContext(Dispatchers.IO) {
        require(s.role == "student") { "Записывать практику может только ученик." }
        val studentId = currentStudentId(s)
        val body = JSONObject()
            .put("student_id", studentId)
            .put("duration_seconds", durationSeconds.coerceAtLeast(0))
            .put("started_at", java.time.Instant.ofEpochMilli(startedAtMillis).toString())
        if (!assignmentId.isNullOrBlank()) body.put("assignment_id", assignmentId)
        request("POST", "/rest/v1/practice_sessions", body, session = s, prefer = "return=representation").getJSONObject(0).getString("id")
    }

    suspend fun resetPracticeStatistics(s: MPSession, studentId: String) = withContext(Dispatchers.IO) {
        require(s.role == "teacher") { "Обнулять статистику может только преподаватель." }
        val body = JSONObject()
            .put("student_id", studentId)
            .put("reset_at", java.time.Instant.now().toString())
            .put("reset_by", s.userId)
        request("POST", "/rest/v1/practice_statistics_resets?on_conflict=student_id", body, session = s, prefer = "resolution=merge-duplicates,return=representation")
    }

    suspend fun updatePracticeReportTeacherComment(s: MPSession, reportId: String, comment: String) = withContext(Dispatchers.IO) {
        require(s.role == "teacher") { "Оставлять отзыв может только преподаватель." }
        request(
            "PATCH",
            "/rest/v1/practice_reports?id=eq.$reportId",
            JSONObject().put("teacher_comment", comment.trim().takeIf { it.isNotBlank() } ?: JSONObject.NULL),
            session = s
        )
    }

    suspend fun deletePracticeReport(s: MPSession, reportId: String) = withContext(Dispatchers.IO) {
        require(s.role == "teacher") { "Удалять отчёты может только преподаватель." }
        val rows = request(
            "GET",
            "/rest/v1/practice_reports?select=audio_storage_path,practice_report_frames(storage_path)&id=eq.$reportId",
            session = s
        )
        require(rows.length() == 1) { "Отчёт не найден или уже удалён." }
        val report = rows.getJSONObject(0)
        val paths = mutableListOf<String>()
        report.optString("audio_storage_path").takeIf { it.isNotBlank() }?.let(paths::add)
        val frames = report.optJSONArray("practice_report_frames") ?: JSONArray()
        for (i in 0 until frames.length()) {
            frames.optJSONObject(i)?.optString("storage_path")?.takeIf { it.isNotBlank() }?.let(paths::add)
        }
        paths.forEach { path -> storageRequest("DELETE", path, s) }
        request("DELETE", "/rest/v1/practice_reports?id=eq.$reportId", session = s)
    }

    suspend fun practiceReports(s: MPSession): JSONArray = withContext(Dispatchers.IO) {
        val filter = if (s.role == "teacher") "teacher_id" else "user_id"
        request("GET", "/rest/v1/practice_reports?select=id,report_mode,audio_storage_path,duration_seconds,student_comment,teacher_comment,created_at,practice_sessions(started_at),students!inner(display_name,$filter),practice_report_frames(storage_path,captured_at_seconds)&students.$filter=eq.${s.userId}&order=created_at.desc", session = s)
    }

    suspend fun signedReportFileUrl(s: MPSession, path: String): String = signedVideoUrl(s, path)

    suspend fun videos(s: MPSession): List<MPVideo> = withContext(Dispatchers.IO) {
        val studentFilter = if (s.role == "teacher") "teacher_id" else "user_id"
        val query = "/rest/v1/video_assets?select=id,storage_path,created_at,students!inner(display_name,$studentFilter),practice_sessions(duration_seconds),video_comments(body,created_at)&students.$studentFilter=eq.${s.userId}&order=created_at.desc"
        val arr = request("GET", query, session = s)
        (0 until arr.length()).map { i ->
            val video = arr.getJSONObject(i)
            val student = video.optJSONObject("students")
            val practiceSession = video.optJSONObject("practice_sessions")
            val comments = video.optJSONArray("video_comments") ?: JSONArray()
            MPVideo(
                video.getString("id"),
                student?.optString("display_name").orEmpty(),
                video.getString("storage_path"),
                video.optString("created_at"),
                practiceSession?.optInt("duration_seconds") ?: 0,
                (0 until comments.length()).map { index ->
                    comments.getJSONObject(index).let { MPVideoComment(it.optString("body"), it.optString("created_at")) }
                }
            )
        }
    }

    suspend fun signedVideoUrl(s: MPSession, storagePath: String): String = withContext(Dispatchers.IO) {
        val response = request(
            "POST",
            "/storage/v1/object/sign/practice-videos/${Uri.encode(storagePath, "/")}",
            JSONObject().put("expiresIn", 3600),
            session = s
        ).getJSONObject(0)
        val signedPath = response.getString("signedURL")
        when {
            signedPath.startsWith("https://") -> signedPath
            signedPath.startsWith("/storage/v1/") -> "$BASE$signedPath"
            else -> "$BASE/storage/v1/${signedPath.trimStart('/')}"
        }
    }

    suspend fun addVideoComment(s: MPSession, videoId: String, body: String) = withContext(Dispatchers.IO) {
        require(body.isNotBlank()) { "Введите комментарий." }
        val comment = JSONObject().put("video_id", videoId).put("author_id", s.userId).put("body", body.trim())
        request("POST", "/rest/v1/video_comments", comment, session = s)
    }

    private suspend fun storageRequest(
        method: String,
        path: String,
        session: MPSession,
        file: File? = null,
        contentType: String = "video/mp4"
    ): Unit = withContext(Dispatchers.IO) {
        val activeSession = sessionForRequest(session)
        val encodedPath = Uri.encode(path, "/")
        val response = executeRequest(
            method,
            "$BASE/storage/v1/object/practice-videos/$encodedPath",
            activeSession.accessToken,
            file = file,
            contentType = contentType
        )
        if (response.statusCode == 401) {
            refreshSession(applicationContext ?: throw SessionExpiredException(), activeSession, force = true)
            throw SupabaseHttpException(401, "session_refreshed", "Сессия обновлена. Повторите действие.")
        }
        response.requireSuccess("Ошибка хранилища")
        Unit
    }

    private suspend fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        token: String? = null,
        prefer: String? = null,
        session: MPSession? = null
    ): JSONArray = withContext(Dispatchers.IO) {
        val activeSession = session?.let { sessionForRequest(it) }
        val response = executeRequest(
            method,
            "$BASE$path",
            activeSession?.accessToken ?: token ?: KEY,
            body = body,
            prefer = prefer
        )
        if (response.statusCode == 401 && activeSession != null) {
            val context = applicationContext ?: throw SessionExpiredException()
            val refreshed = refreshSession(context, activeSession, force = true)
            if (method == "GET") {
                val retryResponse = executeRequest(
                    method,
                    "$BASE$path",
                    refreshed.accessToken,
                    body = body,
                    prefer = prefer
                )
                if (retryResponse.statusCode == 401) {
                    expireSession(context, refreshed, "Сервер отклонил обновлённую сессию. Войдите снова.")
                }
                return@withContext retryResponse.requireSuccess("Ошибка сервера").asJsonArray()
            }
            throw SupabaseHttpException(401, "session_refreshed", "Сессия обновлена. Повторите действие.")
        }
        response.requireSuccess("Ошибка сервера").asJsonArray()
    }

    private data class HttpResponse(val statusCode: Int, val body: String) {
        fun requireSuccess(fallback: String): HttpResponse {
            if (statusCode in 200..299) return this
            val error = runCatching { JSONObject(body) }.getOrNull()
            val message = error?.optString("message").orEmpty()
                .ifBlank { error?.optString("error_description").orEmpty() }
                .ifBlank { error?.optString("msg").orEmpty() }
                .ifBlank { error?.optString("error").orEmpty() }
                .ifBlank { body.take(500) }
                .ifBlank { "$fallback: $statusCode" }
            val code = error?.optString("error_code")?.takeIf(String::isNotBlank)
                ?: error?.optString("code")?.takeIf(String::isNotBlank)
            throw SupabaseHttpException(statusCode, code, message)
        }

        fun asJsonArray(): JSONArray {
            if (body.isBlank()) return JSONArray()
            return if (body.trimStart().startsWith("[")) JSONArray(body) else JSONArray().put(JSONObject(body))
        }
    }

    private fun executeRequest(
        method: String,
        url: String,
        token: String,
        body: JSONObject? = null,
        prefer: String? = null,
        file: File? = null,
        contentType: String = "application/json"
    ): HttpResponse {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = if (file == null) 20_000 else 120_000
            connection.useCaches = false
            connection.setRequestProperty("apikey", KEY)
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null || file != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", contentType)
                if (prefer != null) connection.setRequestProperty("Prefer", prefer)
                if (file != null) {
                    connection.setRequestProperty("x-upsert", "false")
                    connection.setFixedLengthStreamingMode(file.length())
                    file.inputStream().use { input ->
                        connection.outputStream.use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                writeWithTimeout(connection, 120_000) {
                                    output.write(buffer, 0, count)
                                }
                            }
                            writeWithTimeout(connection, 120_000) { output.flush() }
                        }
                    }
                } else if (body != null) {
                    writeWithTimeout(connection, 30_000) {
                        connection.outputStream.use {
                            it.write(body.toString().toByteArray(Charsets.UTF_8))
                        }
                    }
                }
            }
            val statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return HttpResponse(statusCode, responseBody)
        } catch (failure: SocketTimeoutException) {
            throw IOException("Время ожидания ответа Supabase истекло.", failure)
        } catch (failure: UnknownHostException) {
            throw IOException("Не удалось найти сервер Supabase. Проверьте подключение к интернету.", failure)
        } catch (failure: SSLException) {
            throw IOException("Не удалось установить защищённое соединение с Supabase.", failure)
        } finally {
            connection.disconnect()
        }
    }

    private fun writeWithTimeout(
        connection: HttpURLConnection,
        timeoutMillis: Long,
        write: () -> Unit
    ) {
        val timedOut = AtomicBoolean(false)
        val timeout = writeTimeoutScheduler.schedule({
            timedOut.set(true)
            connection.disconnect()
        }, timeoutMillis, TimeUnit.MILLISECONDS)
        try {
            write()
        } catch (failure: IOException) {
            if (timedOut.get()) {
                throw IOException("Время отправки данных в Supabase истекло.", failure)
            }
            throw failure
        } finally {
            timeout.cancel(false)
        }
    }

    private const val MAX_VIDEO_BYTES = 500L * 1024 * 1024
}
