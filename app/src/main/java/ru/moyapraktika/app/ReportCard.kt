package ru.moyapraktika.app

import android.media.MediaPlayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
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

@Composable
internal fun ReportCard(
    report: JSONObject,
    session: MPSession,
    onDelete: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val reportId = report.optString("id")
    val student = report.optJSONObject("students")?.optString("display_name").orEmpty()
    val frames = report.optJSONArray("practice_report_frames")
    val framePaths = remember(reportId) {
        (0 until (frames?.length() ?: 0)).mapNotNull { i ->
            frames?.optJSONObject(i)?.let { it.optString("storage_path") to it.optInt("captured_at_seconds") }
        }
    }
    var audioUrl by remember(reportId) { mutableStateOf<String?>(null) }
    var frameUrls by remember(reportId) { mutableStateOf<List<String?>>(emptyList()) }
    var loading by remember(reportId) { mutableStateOf(true) }
    var loadError by remember(reportId) { mutableStateOf("") }
    var selectedFrame by remember { mutableIntStateOf(-1) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableIntStateOf(0) }
    val player = remember(reportId) { MediaPlayer() }

    LaunchedEffect(reportId) {
        try {
            audioUrl = MPSupabase.signedReportFileUrl(session, report.optString("audio_storage_path"))
            frameUrls = framePaths.map { (path, _) -> runCatching { MPSupabase.signedReportFileUrl(session, path) }.getOrNull() }
        } catch (e: Exception) {
            loadError = e.message ?: "Не удалось загрузить файлы отчёта."
        } finally { loading = false }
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
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (student.isNotBlank()) Text(student, color = Color(0xFF347B62), style = MaterialTheme.typography.titleMedium)
            Text(if (report.optString("report_mode") == "audio_photos") "Аудио + фотокадры" else "Только аудио", style = MaterialTheme.typography.titleSmall)
            Text(report.optString("created_at"), color = Color.Gray, fontSize = 12.sp)
            Text("Длительность: ${report.optInt("duration_seconds") / 60} мин ${report.optInt("duration_seconds") % 60} сек", color = Color.Gray)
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
                        valueRange = 0f..(durationMs.coerceAtLeast(1).toFloat()),
                        enabled = prepared
                    )
                    Text("${positionMs / 60000}:${((positionMs / 1000) % 60).toString().padStart(2, '0')} / ${durationMs / 60000}:${((durationMs / 1000) % 60).toString().padStart(2, '0')}", color = Color.Gray, fontSize = 11.sp)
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
                TextButton(onClick = { confirmDelete = true }, enabled = !deleting) {
                    Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Удалить отчёт", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (selectedFrame >= 0) {
        val url = frameUrls.getOrNull(selectedFrame)
        AlertDialog(
            onDismissRequest = { selectedFrame = -1 },
            confirmButton = { TextButton(onClick = { selectedFrame = -1 }) { Text("Закрыть") } },
            text = {
                if (url != null) AsyncImage(model = url, contentDescription = "Фотокадр", modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp), contentScale = ContentScale.Fit)
            }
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
