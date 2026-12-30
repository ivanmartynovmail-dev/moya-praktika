package ru.moyapraktika.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class MPSession(val accessToken: String, val userId: String, val email: String, val role: String, val displayName: String)
data class MPStudent(val id: String, val displayName: String, val notes: String)
data class MPAssignment(val id: String, val studentId: String, val studentName: String, val title: String, val description: String, val dueDate: String?)

object MPSupabase {
    private const val PREFS = "moya_praktika_auth"
    private const val BASE = SupabaseConfig.PROJECT_URL
    private const val KEY = SupabaseConfig.PUBLISHABLE_KEY

    fun savedSession(context: Context): MPSession? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val token = p.getString("token", null) ?: return null
        val uid = p.getString("uid", null) ?: return null
        return MPSession(token, uid, p.getString("email", "") ?: "", p.getString("role", "") ?: "", p.getString("name", "") ?: "")
    }

    fun saveSession(context: Context, s: MPSession) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("token", s.accessToken).putString("uid", s.userId).putString("email", s.email)
            .putString("role", s.role).putString("name", s.displayName).apply()
    }

    fun clearSession(context: Context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }

    suspend fun signIn(context: Context, email: String, password: String): MPSession = withContext(Dispatchers.IO) {
        val auth = request("POST", "/auth/v1/token?grant_type=password",
            JSONObject().put("email", email.trim()).put("password", password), token = null).getJSONObject(0)
        val uid = auth.getJSONObject("user").getString("id")
        val token = auth.getString("access_token")
        var profile = request("GET", "/rest/v1/profiles?id=eq.$uid&select=role,display_name", token = token)
        if (profile.length() == 0 && email.trim().equals("Ivanmartynovmail@gmail.com", ignoreCase = true)) {
            request("POST", "/functions/v1/bootstrap-teacher", JSONObject(), token = token)
            profile = request("GET", "/rest/v1/profiles?id=eq.$uid&select=role,display_name", token = token)
        }
        if (profile.length() == 0) error("Для аккаунта не создан профиль. Обратитесь к преподавателю.")
        val p = profile.getJSONObject(0)
        val session = MPSession(token, uid, email.trim(), p.getString("role"), p.optString("display_name"))
        saveSession(context, session)
        session
    }

    suspend fun students(s: MPSession): List<MPStudent> = withContext(Dispatchers.IO) {
        val arr = request("GET", "/rest/v1/students?select=id,display_name,notes&teacher_id=eq.${s.userId}&is_active=eq.true&order=display_name.asc", token = s.accessToken)
        (0 until arr.length()).map { i -> arr.getJSONObject(i).let { MPStudent(it.getString("id"), it.getString("display_name"), it.optString("notes")) } }
    }

    suspend fun createStudent(s: MPSession, name: String, notes: String, login: String = "", password: String = ""): JSONObject = withContext(Dispatchers.IO) {
        val body = JSONObject().put("display_name", name).put("notes", notes)
        if (login.isNotBlank()) body.put("login", login)
        if (password.isNotBlank()) body.put("password", password)
        request("POST", "/functions/v1/create-student", body, token = s.accessToken).getJSONObject(0)
    }

    suspend fun deleteStudent(s: MPSession, studentId: String) = withContext(Dispatchers.IO) {
        request("POST", "/functions/v1/delete-student", JSONObject().put("student_id", studentId), token = s.accessToken)
    }

    suspend fun updateStudent(s: MPSession, studentId: String, name: String, notes: String, login: String, password: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("student_id", studentId).put("display_name", name).put("notes", notes)
        if (login.isNotBlank()) body.put("login", login)
        if (password.isNotBlank()) body.put("password", password)
        request("POST", "/functions/v1/update-student", body, token = s.accessToken)
    }

    suspend fun assignments(s: MPSession): List<MPAssignment> = withContext(Dispatchers.IO) {
        val query = if (s.role == "teacher")
            "/rest/v1/assignments?select=id,student_id,title,description,due_date,students(display_name)&teacher_id=eq.${s.userId}&is_active=eq.true&order=created_at.desc"
        else
            "/rest/v1/assignments?select=id,student_id,title,description,due_date,students(display_name)&is_active=eq.true&order=created_at.desc"
        val arr = request("GET", query, token = s.accessToken)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i); val st = o.optJSONObject("students")
            MPAssignment(o.getString("id"), o.getString("student_id"), st?.optString("display_name") ?: "", o.getString("title"), o.optString("description"), o.optString("due_date").takeIf { it.isNotBlank() })
        }
    }

    suspend fun createAssignment(s: MPSession, studentId: String, title: String, description: String, dueDate: String?) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("teacher_id", s.userId).put("student_id", studentId).put("title", title).put("description", description)
        if (!dueDate.isNullOrBlank()) body.put("due_date", dueDate)
        request("POST", "/rest/v1/assignments", body, token = s.accessToken, prefer = "return=representation")
    }

    private fun request(method: String, path: String, body: JSONObject? = null, token: String? = null, prefer: String? = null): JSONArray {
        val c = (URL(BASE + path).openConnection() as HttpURLConnection)
        try {
            c.requestMethod = method
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("apikey", KEY)
            c.setRequestProperty("Authorization", "Bearer ${token ?: KEY}")
            c.setRequestProperty("Accept", "application/json")
            if (body != null) {
                c.doOutput = true; c.setRequestProperty("Content-Type", "application/json")
                if (prefer != null) c.setRequestProperty("Prefer", prefer)
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(raw).optString("message").ifBlank { JSONObject(raw).optString("error_description").ifBlank { raw } } }.getOrDefault(raw)
                error(message.ifBlank { "Ошибка сервера: $code" })
            }
            if (raw.isBlank()) return JSONArray()
            return if (raw.trim().startsWith("[")) JSONArray(raw) else JSONArray().put(JSONObject(raw))
        } finally { c.disconnect() }
    }
}
