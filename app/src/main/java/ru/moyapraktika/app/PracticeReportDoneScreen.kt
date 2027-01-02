package ru.moyapraktika.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
internal fun PracticeReportDoneScreen(
    audioFile: File?,
    frames: List<MPReportFrame>,
    durationSeconds: Int,
    uploading: Boolean,
    uploadMessage: String,
    studentComment: String,
    onCommentChange: (String) -> Unit,
    onUpload: () -> Unit,
    onHome: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Отчёт о занятии", style = MaterialTheme.typography.headlineSmall)
        Text("Аудиозапись: ${if (audioFile?.exists() == true) "готова" else "не найдена"}")
        Text("Длительность: ${durationSeconds / 60} мин ${durationSeconds % 60} сек")
        Text("Фотокадров: ${frames.size}")
        OutlinedTextField(
            value = studentComment,
            onValueChange = onCommentChange,
            label = { Text("Комментарий к занятию") },
            placeholder = { Text("Что получилось, над чем работал, какие есть вопросы…") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 5,
            enabled = !uploading && uploadMessage != "Отчёт отправлен преподавателю."
        )
        Card(shape = RoundedCornerShape(16.dp)) {
            Text("Отправится полная аудиозапись${if (frames.isEmpty()) "." else " и ${frames.size} фотокадров с отметками времени."}", Modifier.padding(16.dp))
        }
        Button(onClick = onUpload, enabled = audioFile?.exists() == true && !uploading && uploadMessage != "Отчёт отправлен преподавателю.", modifier = Modifier.fillMaxWidth()) {
            if (uploading) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
            else Text(if (uploadMessage == "Отчёт отправлен преподавателю.") "Отчёт отправлен" else "Отправить преподавателю")
        }
        if (uploadMessage.startsWith("🎉")) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFFE8F6EC))
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Ура! Задание выполнено!", color = androidx.compose.ui.graphics.Color(0xFF24734F), style = MaterialTheme.typography.titleLarge)
                    Text("Ты отлично поработал! Каждая такая практика делает тебя увереннее. Продолжай в том же духе!", color = androidx.compose.ui.graphics.Color(0xFF286344))
                }
            }
        } else if (uploadMessage.isNotBlank()) {
            Text(
                uploadMessage,
                color = if (uploadMessage.startsWith("Отчёт отправлен")) androidx.compose.ui.graphics.Color(0xFF24734F) else MaterialTheme.colorScheme.error
            )
        }
        OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("На главный экран") }
    }
}
