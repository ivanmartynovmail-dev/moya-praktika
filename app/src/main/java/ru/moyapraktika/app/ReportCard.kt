package ru.moyapraktika.app

import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MoscowZone = ZoneId.of("Europe/Moscow")
private val MoscowDateTime = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm", Locale("ru"))

private fun formatMoscowTime(value: String): String {
    if (value.isBlank()) return "не указано"
    return runCatching { Instant.parse(value).atZone(MoscowZone).format(MoscowDateTime) }.getOrElse { value }
}

@Composable
internal fun ReportCard(
    report: JSONObject,
    session: MPSession,
    onDelete: () -> Unit,
    onSaveTeacherComment: (String, (Boolean, String) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val reportId = report.optString("id")
    val student = report.optJSONObject("students")?.optString("display_name").orEmpty()
    val startedAt = report.optJSONObject("practice_sessions")?.optString("started_at").orEmpty()
    val sentAt = report.optString("created_at")
    val frames = report.optJSONArray("practice_report_frames")
    val framePaths = remember(reportId) {
        (0 until (frames?.length() ?: 0)).mapNotNull { i ->
            frames?.optJSONObject(i)?.let { it.optString("storage_path") to it.optInt("captured_at_seconds") }
        }
    }
    var expanded by remember(reportId) { mutableStateOf(false) }
    var audioUrl by remember(reportId) { mutableStateOf<String?>(null) }
    var frameUrls by remember(reportId) { mutableStateOf<List<String?>>(emptyList()) }
    var loading by remember(reportId) { mutableStateOf(false) }
    var loadError by remember(reportId) { mutableStateOf("") }
    var loadAttempt by remember(reportId) { mutableIntStateOf(0) }
    var selectedFrame by remember { mutableIntStateOf(-1) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var teacherComment by remember(reportId) { mutableStateOf(report.optString("teacher_comment")) }
    var savingComment by remember(reportId) { mutableStateOf(false) }
    var commentFeedback by remember(reportId) { mutableStateOf("") }
    var commentSent by remember(reportId) { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    val player = remember(reportId) { MediaPlayer() }

    LaunchedEffect(reportId, expanded, loadAttempt) {
        if (expanded && audioUrl == null && !loading) {
            loading = true
            try {
                audioUrl = MPSupabase.signedReportFileUrl(session, report.optString("audio_storage_path"))
                frameUrls = framePaths.map { (path, _) -> runCatching { MPSupabase.signedReportFileUrl(session, path) }.getOrNull() }
            } catch (e: Exception) {
                loadError = e.message ?: "Не удалось загрузить файлы отчёта."
            } finally { loading = false }
        }
        if (!expanded && playing) {
            runCatching { player.pause() }
            playing = false
        }
    }
    LaunchedEffect(audioUrl) {
        val url = audioUrl ?: return@LaunchedEffect
        try {
            player.reset()
            player.setDataSource(url)
            player.setOnPreparedListener {
                durationMs = it.duration.coerceAtLeast(0)
                prepared = true
            }
            player.setOnCompletionListener { playing = false; positionMs = 0 }
            player.setOnErrorListener { _, _, _ ->
                loadError = "Не удалось воспроизвести аудиозапись."
                playing = false
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            loadError = "Не удалось подготовить аудио: ${e.localizedMessage}"
        }
    }
    LaunchedEffect(playing, prepared) {
        while (playing && prepared) {
            positionMs = runCatching { player.currentPosition }.getOrDefault(positionMs)
            delay(500)
        }
    }
    DisposableEffect(player) {
        onDispose { runCatching { player.release() } }
    }

    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                Modifier.fillMaxWidth().then(if (session.role == "teacher") Modifier.clickable { expanded = !expanded } else Modifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (student.isNotBlank()) Text(student, color = Color(0xFF16B8AD), style = MaterialTheme.typography.titleMedium)
                    Text(if (report.optString("report_mode") == "audio_photos") "Аудио + фотокадры" else "Аудиозапись", style = MaterialTheme.typography.titleSmall)
                    Text("Отправлено: ${formatMoscowTime(sentAt)} МСК", color = Color.Gray, fontSize = 11.sp)
                    Text("Запись: ${formatMoscowTime(startedAt)} МСК · ${report.optInt("duration_seconds") / 60} мин ${report.optInt("duration_seconds") % 60} сек", color = Color.Gray, fontSize = 11.sp)
                    if (report.optString("student_comment").isNotBlank()) Text("Комментарий ученика: ${report.optString("student_comment")}", color = Color(0xFF20352F), fontSize = 13.sp)
                    if (session.role == "student" && report.optString("teacher_comment").isNotBlank()) {
                        Surface(color = Color(0xFFE6F4EC), shape = RoundedCornerShape(10.dp)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                Text("ОТЗЫВ ПРЕПОДАВАТЕЛЯ", color = Color(0xFF24734F), fontSize = 10.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                                Text(report.optString("teacher_comment"), color = Color(0xFF20352F), fontSize = 14.sp)
                            }
                        }
                    }
                    if (session.role == "teacher") Text(if (expanded) "Нажмите, чтобы свернуть" else "Нажмите, чтобы открыть отчёт", color = Color(0xFF347B62), fontSize = 11.sp)
                }
                if (session.role == "teacher") {
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (expanded) "Свернуть отчёт" else "Развернуть отчёт")
                    }
                }
            }
            if (expanded && session.role == "teacher") {
                Divider()
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (loadError.isNotBlank()) Text(loadError, color = MaterialTheme.colorScheme.error)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        enabled = prepared,
                        onClick = {
                            if (playing) { player.pause(); playing = false }
                            else { player.start(); playing = true }
                        }
                    ) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Воспроизвести или поставить на паузу") }
                    Column(Modifier.weight(1f)) {
                        Slider(
                            value = positionMs.toFloat(),
                            onValueChange = { positionMs = it.toInt() },
                            onValueChangeFinished = { if (prepared) player.seekTo(positionMs) },
                            valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                            enabled = prepared
                        )
                        Text(
                            "${positionMs / 60000}:${((positionMs / 1000) % 60).toString().padStart(2, '0')} / ${durationMs / 60000}:${((durationMs / 1000) % 60).toString().padStart(2, '0')}",
                            color = Color.Gray, fontSize = 11.sp
                        )
                    }
                }
                if (framePaths.isNotEmpty()) {
                    Text("Фотокадры (${framePaths.size})", style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        framePaths.forEachIndexed { index, (_, seconds) ->
                            val url = frameUrls.getOrNull(index)
                            if (url != null) {
                                Column(Modifier.width(116.dp).clickable { selectedFrame = index }) {
                                    AsyncImage(model = url, contentDescription = "Фотокадр ${index + 1}", modifier = Modifier.fillMaxWidth().height(100.dp), contentScale = ContentScale.Crop)
                                    Text("Кадр ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", fontSize = 11.sp, color = Color.Gray)
                                }
                            } else {
                                Surface(Modifier.width(116.dp).height(100.dp), color = Color(0xFFF0F2EF), shape = RoundedCornerShape(8.dp)) {
                                    Box(contentAlignment = Alignment.Center) { Text("Загрузка…", fontSize = 11.sp) }
                                }
                            }
                        }
                    }
                }
                if (session.role == "teacher") {
                    Text("ОБРАТНАЯ СВЯЗЬ УЧЕНИКУ", color = Color(0xFF16B8AD), fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    OutlinedTextField(
                        value = teacherComment,
                        onValueChange = { teacherComment = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        label = { Text("Ваш комментарий к занятию") },
                        placeholder = { Text("Что получилось хорошо? Над чем поработать дальше?") }
                    )
                    Button(
                        onClick = {
                            savingComment = true
                            commentFeedback = ""
                            commentSent = false
                            onSaveTeacherComment(teacherComment) { success, message ->
                                savingComment = false
                                commentSent = success
                                commentFeedback = message
                            }
                        },
                        enabled = teacherComment.isNotBlank() && !savingComment,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (savingComment) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Отправка…")
                        } else Text("Отправить отзыв ученику")
                    }
                    if (commentFeedback.isNotBlank()) {
                        Text(
                            commentFeedback,
                            color = if (commentSent) Color(0xFF24734F) else MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = { confirmDelete = true }, enabled = !deleting) {
                        Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text("Удалить отчёт", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (selectedFrame >= 0) {
        val url = frameUrls.getOrNull(selectedFrame)
        AlertDialog(
            onDismissRequest = { selectedFrame = -1 },
            confirmButton = { TextButton(onClick = { selectedFrame = -1 }) { Text("Закрыть") } },
            text = { if (url != null) AsyncImage(model = url, contentDescription = "Фотокадр", modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp), contentScale = ContentScale.Fit) }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) confirmDelete = false },
            title = { Text("Удалить отчёт?") },
            text = { Text("Будут безвозвратно удалены аудиозапись и все фотокадры этого отчёта.") },
            confirmButton = {
                TextButton(enabled = !deleting, onClick = {
                    deleting = true
                    scope.launch { onDelete(); deleting = false; confirmDelete = false }
                }) { Text(if (deleting) "Удаление…" else "Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !deleting) { Text("Отмена") } }
        )
    }
}
