package ru.moyapraktika.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import org.json.JSONArray

private val MPGreen = Color(0xFF16B8AD)
private val MPInk = Color(0xFF17324D)
private val MPPaper = Color(0xFFF5F8FA)
private val MPMuted = Color(0xFF718394)

@Composable
fun AppEntry() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var session by remember { mutableStateOf(MPSupabase.savedSession(context)) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("Главная") }
    var students by remember { mutableStateOf(emptyList<MPStudent>()) }
    var assignments by remember { mutableStateOf(emptyList<MPAssignment>()) }
    var videos by remember { mutableStateOf(emptyList<MPVideo>()) }
    var practiceReports by remember { mutableStateOf(JSONArray()) }
    var practiceReportsError by remember { mutableStateOf("") }
    var practiceSessions by remember { mutableStateOf(JSONArray()) }
    var practiceStatsResets by remember { mutableStateOf(JSONArray()) }
    var currentStudentId by remember { mutableStateOf<String?>(null) }
    var practiceStatsError by remember { mutableStateOf("") }
    var reportSessionId by remember { mutableStateOf<String?>(null) }
    var resettingStatsStudent by remember { mutableStateOf<MPStudent?>(null) }
    var studentName by remember { mutableStateOf("") }
    var studentNotes by remember { mutableStateOf("") }
    var studentLogin by remember { mutableStateOf("") }
    var studentPassword by remember { mutableStateOf("") }
    var deletingStudent by remember { mutableStateOf<MPStudent?>(null) }
    var deletingAssignment by remember { mutableStateOf<MPAssignment?>(null) }
    var addStudent by remember { mutableStateOf(false) }
    var credentialText by remember { mutableStateOf("") }
    var credentialLogin by remember { mutableStateOf("") }
    var credentialPassword by remember { mutableStateOf("") }
    var editingStudent by remember { mutableStateOf<MPStudent?>(null) }
    var editName by remember { mutableStateOf("") }
    var editNotes by remember { mutableStateOf("") }
    var editLogin by remember { mutableStateOf("") }
    var editPassword by remember { mutableStateOf("") }
    var issueNewPassword by remember { mutableStateOf(false) }
    var assignmentStudent by remember { mutableStateOf<MPStudent?>(null) }
    var editingAssignment by remember { mutableStateOf<MPAssignment?>(null) }
    var assignmentTitle by remember { mutableStateOf("") }
    var assignmentDescription by remember { mutableStateOf("") }
    var assignmentDueDate by remember { mutableStateOf("") }
    var videoPath by remember { mutableStateOf<String?>(null) }
    var videoDurationSeconds by remember { mutableIntStateOf(0) }
    var videoAssignmentId by remember { mutableStateOf<String?>(null) }
    var videoUploading by remember { mutableStateOf(false) }
    var videoUploadMessage by remember { mutableStateOf("") }
    var reportAudioFile by remember { mutableStateOf<File?>(null) }
    var reportFrames by remember { mutableStateOf(emptyList<MPReportFrame>()) }
    var reportDurationSeconds by remember { mutableIntStateOf(0) }
    var reportStartedAtMillis by remember { mutableLongStateOf(0L) }
    var reportStudentComment by remember { mutableStateOf("") }
    var reportUploading by remember { mutableStateOf(false) }
    var reportUploadMessage by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        MPSupabase.setSessionExpiredListener { userId, message ->
            scope.launch {
                if (session?.userId == userId) {
                    MPSupabase.clearSession(context)
                    session = null
                    page = "Главная"
                    error = message
                }
            }
        }
        onDispose { MPSupabase.setSessionExpiredListener(null) }
    }

    fun openVideo(video: MPVideo) {
        val activeSession = session ?: return
        scope.launch {
            try {
                val uri = Uri.parse(MPSupabase.signedVideoUrl(activeSession, video.storagePath))
                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4"))
            } catch (e: ActivityNotFoundException) {
                error = "На устройстве нет приложения для просмотра видео."
            } catch (e: Exception) {
                error = e.message ?: "Не удалось открыть видео."
            }
        }
    }

    fun refresh() {
        val s = session ?: return
        scope.launch {
            busy = true; error = ""
            practiceReportsError = ""
            try {
                if (s.role == "teacher") students = MPSupabase.students(s)
                assignments = MPSupabase.assignments(s)
                videos = MPSupabase.videos(s)
                // Reports are an optional feature until the database migration is applied.
                // A missing reports table must not block student, assignment, or video workflows.
                try {
                    practiceReports = MPSupabase.practiceReports(s)
                    practiceReportsError = ""
                } catch (e: Exception) {
                    practiceReports = JSONArray()
                    practiceReportsError = e.message ?: "Не удалось загрузить отчёты."
                }
                try {
                    practiceSessions = MPSupabase.practiceSessions(s)
                    practiceStatsResets = MPSupabase.practiceStatisticsResets(s)
                    currentStudentId = if (s.role == "student") MPSupabase.currentStudentId(s) else null
                    practiceStatsError = ""
                } catch (e: Exception) {
                    practiceStatsError = e.message ?: "Не удалось загрузить статистику занятий."
                }
            } catch (e: Exception) { error = e.message ?: "Не удалось загрузить данные" }
            busy = false
        }
    }

    LaunchedEffect(session, page) { if (session != null && page != "Запись" && page != "Видео" && page != "Отчёт") refresh() }
    LaunchedEffect(session?.userId, session?.expiresAtEpochSeconds) {
        val activeSession = session ?: return@LaunchedEffect
        if (activeSession.refreshToken.isNullOrBlank()) {
            val secondsUntilExpiry = (activeSession.expiresAtEpochSeconds - System.currentTimeMillis() / 1000).coerceAtLeast(0)
            if (secondsUntilExpiry > 0) delay(secondsUntilExpiry * 1000)
            if (session?.userId == activeSession.userId) {
                MPSupabase.clearSession(context)
                session = null
                error = "Сессия истекла. Войдите снова."
            }
            return@LaunchedEffect
        }
        var refreshFailures = 0
        while (session?.userId == activeSession.userId) {
            val secondsUntilRefresh = (activeSession.expiresAtEpochSeconds - System.currentTimeMillis() / 1000 - 60).coerceAtLeast(0)
            if (secondsUntilRefresh > 0) delay(secondsUntilRefresh * 1000)
            try {
                session = MPSupabase.refreshSession(context, activeSession)
                error = ""
                break
            } catch (e: SessionExpiredException) {
                MPSupabase.clearSession(context)
                session = null
                page = "Главная"
                error = e.message ?: "Сессия истекла. Войдите снова."
                break
            } catch (e: Exception) {
                error = e.message ?: "Не удалось обновить сессию. Проверьте подключение."
                refreshFailures++
                if (refreshFailures >= 5) break
                delay(30_000)
            }
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = MPGreen, secondary = MPInk, background = MPPaper, surface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = MPPaper) {
            if (session == null) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    PracticeBrandMark(modifier = Modifier.size(82.dp))
                    Spacer(Modifier.height(22.dp))
                    Text("МОЯ ПРАКТИКА", color = MPInk, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Войдите в свой кабинет", color = MPMuted)
                    Spacer(Modifier.height(28.dp))
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Логин") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = {
                        scope.launch {
                            busy = true; error = ""
                            try { session = MPSupabase.signIn(context, email, password); page = "Главная" }
                            catch (e: Exception) {
                                val invalidCredentials = e is SupabaseHttpException &&
                                    e.statusCode == 400 &&
                                    (e.errorCode == "invalid_credentials" || e.message.contains("invalid login credentials", ignoreCase = true))
                                error = if (invalidCredentials) {
                                    "Неверный логин или пароль"
                                } else {
                                    e.message ?: "Не удалось войти. Проверьте подключение."
                                }
                            }
                            busy = false
                        }
                    }, enabled = !busy && email.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White) else Text("Войти", fontWeight = FontWeight.Bold)
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp))
                    Spacer(Modifier.height(20.dp))
                    Text("Доступ выдаёт преподаватель. Если вы ученик, используйте полученные логин и пароль.", color = MPMuted, fontSize = 12.sp)
                }
            } else if (page == "Запись") {
                PracticeReportRecordingScreen(
                    plannedMinutes = 20,
                    testDurationSeconds = 5,
                    onFinished = { audio, frames, duration, startedAtMillis, requiredDurationSeconds ->
                        reportAudioFile = audio
                        reportFrames = frames
                        reportDurationSeconds = duration
                        reportStartedAtMillis = startedAtMillis
                        reportStudentComment = ""
                        reportUploadMessage = ""
                        reportSessionId = null
                        val activeSession = session
                        val assignmentId = videoAssignmentId
                        reportUploadMessage = ""
                        if (activeSession != null && duration >= requiredDurationSeconds) {
                            if (assignmentId.isNullOrBlank()) {
                                reportUploadMessage = "Чтобы отметить задание, начните практику кнопкой «Начать задание» в карточке нужного задания."
                            } else {
                                val matchedAssignment = assignments.firstOrNull { it.id == assignmentId }
                                if (matchedAssignment == null) {
                                    reportUploadMessage = "Не удалось найти выбранное задание. Вернитесь на главный экран, обновите список и попробуйте снова."
                                } else {
                                    scope.launch {
                                        try {
                                            MPSupabase.completeAssignment(activeSession, matchedAssignment.id, matchedAssignment.studentId, true)
                                            assignments = MPSupabase.assignments(activeSession)
                                            reportUploadMessage = "🎉 Задание выполнено!"
                                        } catch (e: Exception) {
                                            reportUploadMessage = "Не удалось отметить задание: ${e.message ?: "ошибка сервера"}"
                                        }
                                    }
                                }
                            }
                        }
                        if (activeSession != null) {
                            scope.launch {
                                try {
                                    reportSessionId = MPSupabase.createPracticeSession(
                                        activeSession, duration, startedAtMillis, assignmentId
                                    )
                                    practiceSessions = MPSupabase.practiceSessions(activeSession)
                                } catch (e: Exception) {
                                    reportUploadMessage = "Занятие пока не сохранено в статистике: ${e.message ?: "ошибка сервера"}"
                                }
                                page = "Отчёт"
                            }
                        } else {
                            page = "Отчёт"
                        }
                    },
                    onBack = { page = "Главная"; videoAssignmentId = null }
                )
            } else if (page == "Отчёт") {
                PracticeReportDoneScreen(
                    audioFile = reportAudioFile,
                    frames = reportFrames,
                    durationSeconds = reportDurationSeconds,
                    uploading = reportUploading,
                    uploadMessage = reportUploadMessage,
                    studentComment = reportStudentComment,
                    onCommentChange = { reportStudentComment = it },
                    onUpload = {
                        val activeSession = session
                        val audio = reportAudioFile
                        if (activeSession != null && audio != null) {
                            scope.launch {
                                reportUploading = true
                                reportUploadMessage = ""
                                try {
                                    MPSupabase.uploadPracticeReport(activeSession, audio, reportFrames, videoAssignmentId, reportDurationSeconds, reportStartedAtMillis, reportStudentComment, reportSessionId)
                                    reportUploadMessage = "Отчёт отправлен преподавателю."
                                    refresh()
                                } catch (e: Exception) {
                                    reportUploadMessage = e.message ?: "Не удалось отправить отчёт."
                                }
                                reportUploading = false
                            }
                        }
                    },
                    onHome = { page = "Главная"; videoAssignmentId = null }
                )
            } else if (page == "Видео") {
                DoneScreen(
                    path = videoPath,
                    onHome = { page = "Главная"; videoAssignmentId = null },
                    onHistory = { page = "История" },
                    onUpload = {
                        val activeSession = session
                        val path = videoPath
                        if (activeSession != null && path != null) {
                            scope.launch {
                                videoUploading = true
                                videoUploadMessage = ""
                                try {
                                    MPSupabase.uploadVideo(activeSession, File(path), videoAssignmentId, videoDurationSeconds)
                                    videoUploadMessage = "Видео отправлено преподавателю."
                                    refresh()
                                } catch (e: Exception) {
                                    videoUploadMessage = e.message ?: "Не удалось отправить видео."
                                }
                                videoUploading = false
                            }
                        }
                    },
                    uploading = videoUploading,
                    uploadMessage = videoUploadMessage
                )
            } else if (page == "История") {
                VideosListScreen(
                    videos = videos,
                    isTeacher = false,
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    loading = busy,
                    errorMessage = error,
                    onBack = { page = "Главная" },
                    onOpen = { video -> openVideo(video) },
                    onComment = { _, _, _ -> }
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        PracticeBrandMark(modifier = Modifier.size(38.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("МОЯ ПРАКТИКА", color = MPInk, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text(session!!.displayName.ifBlank { if (session!!.role == "teacher") "Преподаватель" else "Ученик" }, color = MPMuted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { refresh() }) { Icon(Icons.Default.Refresh, null, tint = MPGreen) }
                        IconButton(onClick = { MPSupabase.clearSession(context); session = null; page = "Главная" }) { Icon(Icons.Default.Logout, null, tint = MPGreen) }
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                        when (page) {
                            "Главная" -> {
                                val isTeacher = session!!.role == "teacher"
                                val completedCount = assignments.count { it.completed }
                                val pendingCount = assignments.count { !it.completed }
                                Text(
                                    if (isTeacher) "Панель преподавателя" else "Добро пожаловать, ${session!!.displayName.substringBefore(" ").ifBlank { "музыкант" }}!",
                                    color = MPInk, fontSize = 25.sp, fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (isTeacher) "Всё важное о занятиях — в одном месте." else "Каждое занятие приближает тебя к цели.",
                                    color = MPMuted, fontSize = 14.sp
                                )
                                Card(
                                    shape = RoundedCornerShape(26.dp),
                                    colors = CardDefaults.cardColors(containerColor = MPInk)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(20.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                            Text(
                                                if (isTeacher) "ВАШ КЛАСС" else "ТВОЁ ВРЕМЯ ДЛЯ МУЗЫКИ",
                                                color = Color(0xFF9CE5DF), fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                                letterSpacing = 1.2.sp
                                            )
                                            Text(
                                                if (isTeacher) "Помогайте ученикам расти" else "Небольшая практика — большой результат",
                                                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 25.sp
                                            )
                                            Text(
                                                if (isTeacher) "Ученики, задания и обратная связь" else "Запиши своё занятие и отслеживай прогресс",
                                                color = Color(0xFFD9E7ED), fontSize = 12.sp
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            if (isTeacher) {
                                                Button(
                                                    onClick = { page = "Ученики" },
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDDF7F4), contentColor = MPInk)
                                                ) { Icon(Icons.Default.Groups, null); Spacer(Modifier.width(7.dp)); Text("Мои ученики", fontWeight = FontWeight.Bold) }
                                            } else {
                                                Button(
                                                    onClick = { videoAssignmentId = null; page = "Запись" },
                                                    modifier = Modifier.fillMaxWidth().height(50.dp),
                                                    shape = RoundedCornerShape(14.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD166), contentColor = MPInk)
                                                ) {
                                                    Icon(Icons.Default.MusicNote, null)
                                                    Spacer(Modifier.width(8.dp))
                                                    Text("Начать практику", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = Color(0xFF17324D),
                                            modifier = Modifier.size(58.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    if (isTeacher) Icons.Default.School else Icons.Default.Piano,
                                                    contentDescription = null, tint = Color(0xFFDDF7F4), modifier = Modifier.size(31.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isTeacher) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DashboardMetricCard("УЧЕНИКИ", students.size.toString(), Icons.Default.Groups, Modifier.weight(1f))
                                        DashboardMetricCard("ЗАДАНИЯ", assignments.size.toString(), Icons.Default.Assignment, Modifier.weight(1f))
                                    }
                                    Text("Разделы кабинета", color = MPInk, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    DashboardActionCard("Ученики", "${students.size} учеников · управление кабинетами", Icons.Default.Groups) { page = "Ученики" }
                                    DashboardActionCard("Задания", "${pendingCount} активных · ${completedCount} выполнено", Icons.Default.Assignment) { page = "Задания" }
                                    DashboardActionCard("Статистика", "Практика по каждому ученику и календарь", Icons.Default.Insights) { page = "Статистика" }
                                    DashboardActionCard("Отчёты", "${practiceReports.length()} записей · обратная связь", Icons.Default.Headphones) { page = "Отчёты" }
                                    DashboardActionCard("Добавить ученика", "Создать личный кабинет", Icons.Default.PersonAdd) { addStudent = true }
                                } else {
                                    DashboardActionCard("Моя практика", "Календарь, время занятий и история", Icons.Default.Insights) { page = "Практика" }
                                    Card(
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White)
                                    ) {
                                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("Твой прогресс", color = MPInk, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                Surface(color = Color(0xFFE2F7F5), shape = RoundedCornerShape(20.dp)) {
                                                    Text("Всё получится", color = MPGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                }
                                            }
                                            Text(
                                                if (practiceReports.length() == 0) "Начни с первой записи — здесь будет собираться история твоих занятий."
                                                else "Уже отправлено ${practiceReports.length()} записей. Продолжай заниматься регулярно!",
                                                color = MPMuted, fontSize = 13.sp
                                            )
                                            TextButton(onClick = { page = "Отчёты" }, contentPadding = PaddingValues(0.dp)) {
                                                Text("Мои записи и отзывы", color = MPGreen, fontWeight = FontWeight.Bold)
                                                Icon(Icons.Default.ChevronRight, null, tint = MPGreen)
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Мои задания", color = MPInk, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        if (assignments.isNotEmpty()) Text("$pendingCount осталось · $completedCount готово", color = MPMuted, fontSize = 11.sp)
                                    }
                                    if (assignments.isEmpty()) {
                                        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(Icons.Default.AutoAwesome, null, tint = MPGreen, modifier = Modifier.size(28.dp))
                                                Spacer(Modifier.height(7.dp))
                                                Text("Пока нет заданий", color = MPInk, fontWeight = FontWeight.Bold)
                                                Text("Можешь начать самостоятельную практику прямо сейчас.", color = MPMuted, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                    assignments.forEach { assignment ->
                                        AssignmentCard(
                                            assignment,
                                            showStudent = false,
                                            onRecord = { item -> videoAssignmentId = item.id; page = "Запись" }
                                        )
                                    }
                                }
                            }
                            "Статистика" -> {
                                Text("Статистика занятий", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("Общая картина и отдельная история каждого ученика.", color = MPMuted, fontSize = 13.sp)
                                if (practiceStatsError.isNotBlank()) Text(practiceStatsError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                PracticeStatisticsCard(
                                    title = "Все ученики",
                                    studentId = null,
                                    sessions = practiceSessions,
                                    resetAt = null,
                                    resets = practiceStatsResets,
                                    showReset = false,
                                    onReset = {}
                                )
                                students.forEach { student ->
                                    val resetAt = (0 until practiceStatsResets.length()).firstNotNullOfOrNull { index ->
                                        practiceStatsResets.optJSONObject(index)?.takeIf { it.optString("student_id") == student.id }?.optString("reset_at")
                                    }
                                    PracticeStatisticsCard(
                                        title = student.displayName,
                                        studentId = student.id,
                                        sessions = practiceSessions,
                                        resetAt = resetAt,
                                        resets = practiceStatsResets,
                                        showReset = true,
                                        onReset = { resettingStatsStudent = student }
                                    )
                                }
                                if (students.isEmpty()) Text("Добавьте ученика, чтобы видеть его статистику.", color = MPMuted)
                            }
                            "Практика" -> {
                                Text("Моя практика", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("Календарь занятий и личная история.", color = MPMuted, fontSize = 13.sp)
                                if (practiceStatsError.isNotBlank()) Text(practiceStatsError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                PracticeStatisticsCard(
                                    title = "Твоя практика",
                                    studentId = currentStudentId,
                                    sessions = practiceSessions,
                                    resetAt = (0 until practiceStatsResets.length()).firstNotNullOfOrNull { index ->
                                        practiceStatsResets.optJSONObject(index)?.takeIf { it.optString("student_id") == currentStudentId }?.optString("reset_at")
                                    },
                                    resets = practiceStatsResets,
                                    showReset = false,
                                    onReset = {}
                                )
                            }
                            "Отчёты" -> {
                                Text("Отчёты и история занятий", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Text("Аудиозаписи и фотокадры", color = MPGreen, fontWeight = FontWeight.SemiBold)
                                if (practiceReportsError.isNotBlank()) Text("Не удалось загрузить аудиоотчёты: $practiceReportsError", color = MaterialTheme.colorScheme.error)
                                if (practiceReports.length() == 0 && practiceReportsError.isBlank()) Text("Пока нет отправленных аудиоотчётов.", color = MPMuted)
                                for (index in 0 until practiceReports.length()) {
                                    val report = practiceReports.optJSONObject(index) ?: continue
                                    ReportCard(report = report, session = session!!, onDelete = {
                                        val active = session
                                        val reportId = report.optString("id")
                                        if (active != null && reportId.isNotBlank()) scope.launch {
                                            busy = true
                                            try {
                                                MPSupabase.deletePracticeReport(active, reportId)
                                                practiceReports = MPSupabase.practiceReports(active)
                                            } catch (e: Exception) { error = e.message ?: "Не удалось удалить отчёт." }
                                            busy = false
                                        }
                                    }, onSaveTeacherComment = { comment, onResult ->
                                        val active = session
                                        val reportId = report.optString("id")
                                        if (active != null && reportId.isNotBlank()) scope.launch {
                                            busy = true
                                            error = ""
                                            try {
                                                MPSupabase.updatePracticeReportTeacherComment(active, reportId, comment)
                                                practiceReports = MPSupabase.practiceReports(active)
                                                onResult(true, "Отзыв отправлен ученику.")
                                            } catch (e: Exception) {
                                                val message = e.message ?: "Не удалось отправить отзыв ученику."
                                                error = message
                                                onResult(false, message)
                                            }
                                            busy = false
                                        } else onResult(false, "Не удалось определить отчёт или сессию.")
                                    })
                                }
                                Spacer(Modifier.height(8.dp))
                                
                            }
                            "Ученики" -> {
                                Text("Мои ученики", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Button(onClick = { addStudent = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Text("Добавить ученика") }
                                students.forEach { st ->
                                    Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                            Text(st.displayName, color = MPInk, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                            if (st.notes.isNotBlank()) Text(st.notes, color = MPMuted, fontSize = 12.sp)
                                            if (!st.login.isNullOrBlank()) Text("Логин: ${st.login}", color = MPMuted, fontSize = 12.sp)
                                            Column {
                                                TextButton(onClick = { editingStudent = st; editName = st.displayName; editNotes = st.notes; editLogin = ""; editPassword = ""; issueNewPassword = false }) { Text("Изменить", color = MPGreen) }
                                                TextButton(onClick = { editingAssignment = null; assignmentStudent = st; assignmentTitle = ""; assignmentDescription = ""; assignmentDueDate = "" }) { Text("Назначить задание", color = MPGreen) }
                                                TextButton(onClick = { deletingStudent = st }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                                            }
                                        }
                                    }
                                }
                                if (students.isEmpty() && !busy) Text("Пока учеников нет. Добавьте первого ученика.", color = MPMuted)
                            }
                            "Задания" -> {
                                if (session!!.role == "teacher") {
                                    Text("Домашние задания", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                    students.forEach { st ->
                                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(st.displayName, Modifier.weight(1f), color = MPInk, fontWeight = FontWeight.SemiBold)
                                                TextButton(onClick = { editingAssignment = null; assignmentStudent = st; assignmentTitle = ""; assignmentDescription = ""; assignmentDueDate = "" }) { Text("Добавить +") }
                                            }
                                        }
                                    }
                                    Text("Назначенные задания", color = MPInk, fontWeight = FontWeight.Bold)
                                    assignments.forEach { assignment ->
                                        AssignmentCard(
                                            assignment,
                                            true,
                                            onEdit = {
                                                editingAssignment = assignment
                                                assignmentStudent = students.firstOrNull { it.id == assignment.studentId }
                                                assignmentTitle = assignment.title
                                                assignmentDescription = assignment.description
                                                assignmentDueDate = assignment.dueDate.orEmpty()
                                            },
                                            onDelete = { deletingAssignment = assignment }
                                        )
                                    }
                                } else {
                                    Text("Мои задания", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                    if (assignments.isEmpty() && !busy) Text("Пока нет назначенных заданий.", color = MPMuted)
                                    assignments.forEach { assignment ->
                                        AssignmentCard(
                                            assignment,
                                            showStudent = false,
                                            onRecord = { item -> videoAssignmentId = item.id; page = "Запись" }
                                        )
                                    }
                                }
                            }
                            else -> Text("Выберите раздел", color = MPInk)
                        }
                        if (busy) CircularProgressIndicator(color = MPGreen, modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                    NavigationBar(containerColor = Color.White) {
                        val tabs = if (session!!.role == "teacher") listOf("Главная", "Ученики", "Задания", "Статистика", "Отчёты") else listOf("Главная", "Задания", "Практика", "Отчёты")
                        val icons = if (session!!.role == "teacher") listOf(Icons.Default.Home, Icons.Default.Groups, Icons.Default.Assignment, Icons.Default.Insights, Icons.Default.Assessment) else listOf(Icons.Default.Home, Icons.Default.Assignment, Icons.Default.Insights, Icons.Default.Assessment)
                        tabs.forEachIndexed { i, tab ->
                            NavigationBarItem(selected = page == tab, onClick = { page = tab }, icon = { Icon(icons[i], null) }, label = { Text(tab, fontSize = 10.sp) })
                        }
                    }
                }
            }
        }
    }

    if (resettingStatsStudent != null && session?.role == "teacher") {
        val targetStudent = resettingStatsStudent!!
        AlertDialog(
            onDismissRequest = { if (!busy) resettingStatsStudent = null },
            title = { Text("Обнулить статистику?") },
            text = {
                Text("Статистика ученика «${targetStudent.displayName}» начнётся с текущего момента. Все прежние записи занятий останутся в базе и не будут удалены.")
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        error = ""
                        try {
                            MPSupabase.resetPracticeStatistics(session!!, targetStudent.id)
                            practiceStatsResets = MPSupabase.practiceStatisticsResets(session!!)
                            resettingStatsStudent = null
                        } catch (e: Exception) {
                            error = e.message ?: "Не удалось обнулить статистику."
                        }
                        busy = false
                    }
                }) { Text("Обнулить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { resettingStatsStudent = null }) { Text("Отмена") }
            }
        )
    }

    if (addStudent && session?.role == "teacher") {
        AlertDialog(onDismissRequest = { addStudent = false }, title = { Text("Новый ученик") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = studentName, onValueChange = { studentName = it }, label = { Text("Имя и фамилия") }, singleLine = true)
                    OutlinedTextField(value = studentNotes, onValueChange = { studentNotes = it }, label = { Text("Примечание (необязательно)") })
                    OutlinedTextField(value = studentLogin, onValueChange = { studentLogin = it.take(254) }, label = { Text("Логин ученика — email *") }, singleLine = true, placeholder = { Text("Введите email для входа") })
                    OutlinedTextField(value = studentPassword, onValueChange = { studentPassword = it.take(72) }, label = { Text("Пароль ученика *") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), placeholder = { Text("Задайте свой пароль, минимум 8 символов") })
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = studentName.trim().length >= 2 && studentLogin.matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) && studentPassword.length in 8..72 && !busy, onClick = {
                    scope.launch {
                        busy = true; error = ""
                        try {
                            val result = MPSupabase.createStudent(session!!, studentName.trim(), studentNotes.trim(), studentLogin.trim(), studentPassword)
                            credentialLogin = result.getString("login")
                            credentialPassword = result.getString("password")
                            credentialText = "Ученик: " + result.getJSONObject("student").optString("display_name")
                            studentName = ""; studentNotes = ""; studentLogin = ""; studentPassword = ""; addStudent = false; refresh()
                        } catch (e: Exception) { error = e.message ?: "Не удалось создать ученика" }
                        busy = false
                    }
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { addStudent = false }) { Text("Отмена") } })
    }

    if (credentialText.isNotBlank()) {
        AlertDialog(onDismissRequest = { credentialText = ""; credentialLogin = ""; credentialPassword = "" }, title = { Text("Данные для входа") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(credentialText)
                    OutlinedTextField(value = credentialLogin, onValueChange = {}, readOnly = true, label = { Text("Логин") }, singleLine = true, trailingIcon = {
                        IconButton(onClick = { clipboard.setText(AnnotatedString(credentialLogin)) }) { Icon(Icons.Default.ContentCopy, "Скопировать логин") }
                    })
                    OutlinedTextField(value = credentialPassword, onValueChange = {}, readOnly = true, label = { Text("Пароль") }, singleLine = true, trailingIcon = {
                        IconButton(onClick = { clipboard.setText(AnnotatedString(credentialPassword)) }) { Icon(Icons.Default.ContentCopy, "Скопировать пароль") }
                    })
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString("Логин: " + credentialLogin + "\nПароль: " + credentialPassword)) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text("Скопировать всё")
                    }
                    Text("Сохраните данные и передайте ученику или родителю.", color = MPMuted, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(onClick = { credentialText = ""; credentialLogin = ""; credentialPassword = "" }) { Text("Готово") } })
    }


    if (editingStudent != null && session?.role == "teacher") {
        AlertDialog(onDismissRequest = { editingStudent = null }, title = { Text("Данные ученика") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Имя и фамилия") }, singleLine = true)
                    OutlinedTextField(value = editNotes, onValueChange = { editNotes = it }, label = { Text("Примечание") })
                    OutlinedTextField(value = editLogin, onValueChange = { editLogin = it.take(254) }, label = { Text("Новый логин — email (необязательно)") }, singleLine = true, placeholder = { Text("Оставьте пустым без изменений") })
                    OutlinedTextField(value = editPassword, onValueChange = { editPassword = it.take(72) }, label = { Text("Новый пароль (необязательно)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), placeholder = { Text("От 8 символов") })
                    TextButton(onClick = { issueNewPassword = true }, enabled = !issueNewPassword) {
                        Text(if (issueNewPassword) "Будет выдан новый пароль" else "Выдать новый пароль")
                    }
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = editName.trim().length >= 2 && editPassword.length != 1 && (editPassword.isBlank() || editPassword.length >= 8) && !busy, onClick = {
                    scope.launch {
                        busy = true; error = ""
                        try {
                            val result = MPSupabase.updateStudent(
                                session!!, editingStudent!!.id, editName.trim(), editNotes.trim(),
                                editLogin.trim(), editPassword, issueNewPassword
                            )
                            if (issueNewPassword || editPassword.isNotBlank() || editLogin.isNotBlank()) {
                                credentialText = "Данные для входа: ${editingStudent!!.displayName}"
                                credentialLogin = result.optString("login")
                                credentialPassword = result.optString("password").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                            }
                            editingStudent = null
                            refresh()
                        } catch (e: Exception) { error = e.message ?: "Не удалось изменить ученика" }
                        busy = false
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editingStudent = null }) { Text("Отмена") } })
    }

    if (deletingStudent != null && session?.role == "teacher") {
        AlertDialog(onDismissRequest = { deletingStudent = null }, title = { Text("Удалить ученика?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Будет удалён аккаунт " + deletingStudent!!.displayName + ", его задания и связанные записи. Это действие нельзя отменить.")
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                scope.launch {
                    busy = true; error = ""
                    try { MPSupabase.deleteStudent(session!!, deletingStudent!!.id); deletingStudent = null; refresh() }
                    catch (e: Exception) { error = e.message ?: "Не удалось удалить ученика" }
                    busy = false
                }
            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingStudent = null }) { Text("Отмена") } })
    }

    if (deletingAssignment != null && session?.role == "teacher") {
        AlertDialog(
            onDismissRequest = { deletingAssignment = null },
            title = { Text("Удалить задание?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Задание «${deletingAssignment!!.title}» будет удалено. Связанные видео сохранятся.")
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    scope.launch {
                        busy = true
                        error = ""
                        try {
                            MPSupabase.deleteAssignment(session!!, deletingAssignment!!.id)
                            deletingAssignment = null
                            refresh()
                        } catch (e: Exception) { error = e.message ?: "Не удалось удалить задание" }
                        busy = false
                    }
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingAssignment = null }) { Text("Отмена") } }
        )
    }

    if (assignmentStudent != null && session != null) {
        AlertDialog(onDismissRequest = { assignmentStudent = null; editingAssignment = null }, title = { Text(if (editingAssignment == null) "Новое задание" else "Изменить задание") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ученик: ${assignmentStudent!!.displayName}", color = MPMuted)
                    OutlinedTextField(value = assignmentTitle, onValueChange = { assignmentTitle = it }, label = { Text("Название задания") }, singleLine = true)
                    OutlinedTextField(value = assignmentDescription, onValueChange = { assignmentDescription = it }, label = { Text("Что нужно сделать") }, minLines = 2)
                            OutlinedTextField(value = assignmentDueDate, onValueChange = { assignmentDueDate = it }, label = { Text("Срок выполнения (ГГГГ-ММ-ДД)") }, placeholder = { Text("2027-01-15") }, singleLine = true)
                            Text("Оставьте поле пустым, если срок не ограничен.", color = MPMuted, fontSize = 11.sp)
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = assignmentTitle.isNotBlank() && !busy, onClick = {
                    scope.launch {
                        busy = true; error = ""
                        try {
                            val activeEdit = editingAssignment
                            val deadline = assignmentDueDate.trim().takeIf { it.isNotBlank() }
                            val validDeadline = deadline == null || runCatching { LocalDate.parse(deadline); true }.getOrDefault(false)
                            if (!validDeadline) {
                                error("Укажите корректную дату в формате ГГГГ-ММ-ДД.")
                                busy = false
                                return@launch
                            }
                            if (activeEdit == null) {
                                MPSupabase.createAssignment(session!!, assignmentStudent!!.id, assignmentTitle.trim(), assignmentDescription.trim(), deadline)
                             } else {
                                MPSupabase.updateAssignment(session!!, activeEdit.id, assignmentTitle.trim(), assignmentDescription.trim(), deadline)
                             }
                            assignmentTitle = ""; assignmentDescription = ""; assignmentDueDate = ""; assignmentStudent = null; editingAssignment = null; refresh()
                        } catch (e: Exception) { error = e.message ?: "Не удалось сохранить задание" }
                        busy = false
                    }
                }) { Text("Назначить") }
            },
            dismissButton = { TextButton(onClick = { assignmentStudent = null; editingAssignment = null }) { Text("Отмена") } })
    }
}


@Composable
private fun DashboardMetricCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFE8F3F0), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = MPGreen, modifier = Modifier.size(20.dp)) }
            }
            Column {
                Text(label, color = MPMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                Text(value, color = MPInk, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DashboardActionCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFE8F3F0), modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = MPGreen) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = MPInk, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, color = MPMuted, fontSize = 11.sp)
            }
            Icon(Icons.Default.ChevronRight, null, tint = MPMuted)
        }
    }
}

@Composable
private fun AssignmentCard(
    item: MPAssignment,
    showStudent: Boolean,
    onRecord: ((MPAssignment) -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val overdue = !item.completed && item.dueDate != null && assignmentDeadlineStatus(item.dueDate).startsWith("Просрочено")
    val cardColor = when {
        item.completed -> Color(0xFFEAF6EE)
        overdue -> Color(0xFFFFEFED)
        else -> Color(0xFFFFF8E8)
    }
    val statusColor = when {
        item.completed -> Color(0xFF24734F)
        overdue -> Color(0xFFB3261E)
        else -> Color(0xFF9A5B00)
    }
    val statusText = when {
        item.completed -> "ВЫПОЛНЕНО"
        item.dueDate == null -> "ЖДЁТ ВЫПОЛНЕНИЯ"
        else -> assignmentDeadlineStatus(item.dueDate).uppercase()
    }
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = cardColor)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(color = statusColor, shape = RoundedCornerShape(8.dp)) {
                    Text(statusText, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
                if (showStudent && item.studentName.isNotBlank()) Text(item.studentName, color = MPInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(item.title, color = MPInk, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (item.description.isNotBlank()) Text(item.description, color = MPInk, fontSize = 14.sp)
            if (item.dueDate != null) {
                Surface(color = if (overdue) Color(0xFFFFDAD6) else Color(0xFFFFE6B0), shape = RoundedCornerShape(12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = statusColor, modifier = Modifier.size(21.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("СРОК ВЫПОЛНЕНИЯ", color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            Text(formatAssignmentDate(item.dueDate), color = statusColor, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            if (!item.completed) Text(assignmentDeadlineStatus(item.dueDate), color = statusColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else Text("Срок выполнения не установлен", color = MPMuted, fontSize = 12.sp)
            Text("Назначено: ${formatAssignmentCreatedAt(item.createdAt)}", color = MPMuted, fontSize = 11.sp)
            if (item.completed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF24734F))
                    Spacer(Modifier.width(7.dp))
                    Text("Отличная работа! Задание выполнено.", color = Color(0xFF24734F), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                item.completedAt?.takeIf { it.isNotBlank() }?.let { completedAt ->
                    Text(
                        "Выполнено: ${formatAssignmentCreatedAt(completedAt)}",
                        color = Color(0xFF24734F),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else if (onRecord != null) {
                Text("Выполни практику и отправь запись преподавателю. После нужной продолжительности задание отметится автоматически.", color = MPInk, fontSize = 12.sp)
                Button(onClick = { onRecord(item) }, modifier = Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16B8AD))) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(7.dp))
                    Text("Начать задание", fontWeight = FontWeight.Bold)
                }
            }
            if (onEdit != null || onDelete != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onEdit?.let { TextButton(onClick = it) { Text("Изменить") } }
                    onDelete?.let { TextButton(onClick = it) { Text("Удалить", color = MaterialTheme.colorScheme.error) } }
                }
            }
        }
    }
}
@Composable
private fun VideosListScreen(
    videos: List<MPVideo>,
    isTeacher: Boolean,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    errorMessage: String = "",
    onBack: () -> Unit,
    onOpen: (MPVideo) -> Unit,
    onComment: (MPVideo, String, () -> Unit) -> Unit
) {
    Column(modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = onBack) { Text("← Назад", color = MPGreen) }
        Text(if (isTeacher) "Видеоотчёты учеников" else "Мои видеоотчёты", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (loading) CircularProgressIndicator(color = MPGreen, modifier = Modifier.align(Alignment.CenterHorizontally))
        if (errorMessage.isNotBlank()) Text(errorMessage, color = MaterialTheme.colorScheme.error)
        if (videos.isEmpty()) Text("Загруженных видео пока нет.", color = MPMuted)
        videos.forEach { video ->
            var comment by remember(video.id) { mutableStateOf("") }
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (video.studentName.isNotBlank()) Text(video.studentName, color = MPGreen, fontWeight = FontWeight.Bold)
                    Text(video.createdAt, color = MPMuted, fontSize = 11.sp)
                    if (video.durationSeconds > 0) {
                        Text(
                            "Длительность: ${video.durationSeconds / 60} мин ${video.durationSeconds % 60} сек",
                            color = MPMuted,
                            fontSize = 12.sp
                        )
                    }
                    Button(onClick = { onOpen(video) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Смотреть видео")
                    }
                    video.comments.forEach { item ->
                        Text("Комментарий преподавателя: ${item.body}", color = MPInk, fontSize = 13.sp)
                    }
                    if (isTeacher) {
                        OutlinedTextField(
                            value = comment,
                            onValueChange = { comment = it },
                            label = { Text("Комментарий ученику") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                        TextButton(enabled = comment.isNotBlank(), onClick = { onComment(video, comment) { comment = "" } }) {
                            Text("Отправить комментарий")
                        }
                    }
                }
            }
        }
    }
}

private fun formatAssignmentCreatedAt(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm").withZone(ZoneId.of("Europe/Moscow")).format(Instant.parse(value)) + " МСК"
}.getOrDefault(value)

private fun formatAssignmentDate(value: String): String = runCatching {
    LocalDate.parse(value).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
}.getOrDefault(value)

private fun assignmentDeadlineStatus(value: String): String = runCatching {
    val today = LocalDate.now(ZoneId.of("Europe/Moscow"))
    val days = ChronoUnit.DAYS.between(today, LocalDate.parse(value))
    when {
        days < 0 -> "Просрочено на ${-days} дн."
        days == 0L -> "Срок сегодня"
        days == 1L -> "Остался 1 день"
        else -> "Осталось ${days} дн."
    }
}.getOrDefault("Срок указан")



private data class MPPracticeStatEntry(
    val startedAt: java.time.ZonedDateTime,
    val durationSeconds: Int
)

@Composable
private fun PracticeStatisticsCard(
    title: String,
    studentId: String?,
    sessions: JSONArray,
    resetAt: String?,
    resets: JSONArray,
    showReset: Boolean,
    onReset: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val resetInstant = resetAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    val resetByStudent = remember(resets) {
        buildMap<String, Instant> {
            for (index in 0 until resets.length()) {
                val item = resets.optJSONObject(index) ?: continue
                val id = item.optString("student_id")
                val instant = runCatching { Instant.parse(item.optString("reset_at")) }.getOrNull()
                if (id.isNotBlank() && instant != null) put(id, instant)
            }
        }
    }
    val entries = (0 until sessions.length()).mapNotNull { index ->
        val item = sessions.optJSONObject(index) ?: return@mapNotNull null
        val sessionStudentId = item.optString("student_id")
        if (studentId != null && sessionStudentId != studentId) return@mapNotNull null
        val started = runCatching { Instant.parse(item.optString("started_at")) }.getOrNull() ?: return@mapNotNull null
        val effectiveReset = if (studentId == null) resetByStudent[sessionStudentId] else resetInstant
        if (effectiveReset != null && !started.isAfter(effectiveReset)) return@mapNotNull null
        MPPracticeStatEntry(started.atZone(zone), item.optInt("duration_seconds").coerceAtLeast(0))
    }.sortedByDescending { it.startedAt }

    val today = LocalDate.now(zone)
    val weekStart = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val monthStart = today.withDayOfMonth(1)
    val weekSeconds = entries.filter { !it.startedAt.toLocalDate().isBefore(weekStart) && !it.startedAt.toLocalDate().isAfter(today) }.sumOf { it.durationSeconds }
    val monthSeconds = entries.filter { !it.startedAt.toLocalDate().isBefore(monthStart) && !it.startedAt.toLocalDate().isAfter(today) }.sumOf { it.durationSeconds }
    fun duration(seconds: Int): String {
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        return if (hours > 0) "${hours} ч ${minutes} мин" else "${minutes} мин"
    }

    var displayedMonth by remember(studentId, title) { mutableStateOf(today.withDayOfMonth(1)) }
    var selectedDate by remember(studentId, title) { mutableStateOf(today) }
    var historyExpanded by remember(studentId, title) { mutableStateOf(false) }
    val monthDays = displayedMonth.lengthOfMonth()
    val firstOffset = displayedMonth.dayOfWeek.value - 1
    val weeks = (firstOffset + monthDays + 6) / 7
    val entriesByDate = entries.groupBy { it.startedAt.toLocalDate() }
    val selectedEntries = entriesByDate[selectedDate].orEmpty()

    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = MPInk, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                if (showReset) TextButton(onClick = onReset) { Text("Обнулить", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("ЭТА НЕДЕЛЯ", color = MPMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(duration(weekSeconds), color = MPInk, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("ЭТОТ МЕСЯЦ", color = MPMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(duration(monthSeconds), color = MPInk, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            HorizontalDivider(color = Color(0xFFE8EEF2))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("История практики", color = MPInk, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1); selectedDate = displayedMonth }) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Предыдущий месяц", tint = MPGreen)
                }
                Text(displayedMonth.format(DateTimeFormatter.ofPattern("LLLL yyyy", java.util.Locale("ru"))), color = MPInk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1); selectedDate = displayedMonth }) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Следующий месяц", tint = MPGreen)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
                    Text(it, color = MPMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            repeat(weeks) { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(7) { weekday ->
                        val dayNumber = week * 7 + weekday - firstOffset + 1
                        if (dayNumber in 1..monthDays) {
                            val date = displayedMonth.withDayOfMonth(dayNumber)
                            val hasPractice = entriesByDate[date]?.isNotEmpty() == true
                            val isSelected = selectedDate == date
                            Card(
                                onClick = { selectedDate = date },
                                modifier = Modifier.weight(1f).height(37.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = when {
                                        isSelected -> Color(0xFFDDF4EF)
                                        hasPractice -> Color(0xFFF0F8F5)
                                        else -> Color(0xFFF6F8FA)
                                    }
                                )
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text(dayNumber.toString(), color = if (isSelected) MPGreen else MPInk, fontSize = 11.sp, fontWeight = if (isSelected || hasPractice) FontWeight.Bold else FontWeight.Normal)
                                        if (hasPractice) Box(Modifier.size(4.dp).background(MPGreen, RoundedCornerShape(50)))
                                    }
                                }
                            }
                        } else {
                            Spacer(Modifier.weight(1f).height(37.dp))
                        }
                    }
                }
            }
            Text(selectedDate.format(DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("ru"))), color = MPInk, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            if (selectedEntries.isEmpty()) {
                Text("В этот день занятий не было.", color = MPMuted, fontSize = 11.sp)
            } else {
                selectedEntries.forEach { entry ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.startedAt.format(DateTimeFormatter.ofPattern("HH:mm")), color = MPMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text(duration(entry.durationSeconds), color = MPInk, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
            }
            TextButton(onClick = { historyExpanded = !historyExpanded }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (historyExpanded) "Свернуть историю" else "Вся история занятий", color = MPGreen, fontSize = 12.sp)
                Icon(if (historyExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = MPGreen)
            }
            if (historyExpanded) {
                if (entries.isEmpty()) {
                    Text("После следующей практики здесь появится история занятий.", color = MPMuted, fontSize = 12.sp)
                } else {
                    entries.forEach { entry ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.startedAt.format(DateTimeFormatter.ofPattern("d MMMM, EEEE", java.util.Locale("ru"))), color = MPInk, fontSize = 12.sp)
                                Text(entry.startedAt.format(DateTimeFormatter.ofPattern("HH:mm")), color = MPMuted, fontSize = 11.sp)
                            }
                            Text(duration(entry.durationSeconds), color = MPInk, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }
            }
            if (resetInstant != null) Text("Статистика считается с ${resetInstant.atZone(zone).format(DateTimeFormatter.ofPattern("d.MM.yyyy HH:mm"))}", color = MPMuted, fontSize = 10.sp)
        }
    }
}

