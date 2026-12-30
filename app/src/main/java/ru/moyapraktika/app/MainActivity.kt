package ru.moyapraktika.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

private val Ink = Color(0xFF182638)
private val Accent = Color(0xFF2E806A)
private val Paper = Color(0xFFF5F3EE)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MoyaPraktikaApp() }
    }
}

@Composable
private fun MoyaPraktikaApp() {
    val context = LocalContext.current
    val videoDirectory = remember { File(context.filesDir, "practice_videos") }
    var page by remember { mutableStateOf(AppPage.HOME) }
    var plannedMinutes by remember { mutableIntStateOf(20) }
    var lastVideo by remember { mutableStateOf<String?>(null) }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink,
            secondary = Accent,
            background = Paper,
            surface = Color.White
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            when (page) {
                AppPage.HOME -> HomeScreen(
                    plannedMinutes = plannedMinutes,
                    onMinutesChange = { plannedMinutes = it },
                    onStart = { page = AppPage.RECORD },
                    onHistory = { page = AppPage.HISTORY }
                )
                AppPage.RECORD -> RecordingScreen(
                    plannedMinutes = plannedMinutes,
                    onFinished = { path ->
                        lastVideo = path
                        page = AppPage.DONE
                    },
                    onBack = { page = AppPage.HOME }
                )
                AppPage.DONE -> DoneScreen(
                    path = lastVideo,
                    onHome = { page = AppPage.HOME },
                    onHistory = { page = AppPage.HISTORY }
                )
                AppPage.HISTORY -> HistoryScreen(
                    videoDirectory = videoDirectory,
                    onBack = { page = AppPage.HOME }
                )
            }
        }
    }
}

private enum class AppPage { HOME, RECORD, DONE, HISTORY }

@Composable
private fun HomeScreen(
    plannedMinutes: Int,
    onMinutesChange: (Int) -> Unit,
    onStart: () -> Unit,
    onHistory: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("МОЯ ПРАКТИКА", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
                Text("Домашние занятия по музыке", color = Color.Gray, fontSize = 13.sp)
            }
            Icon(Icons.Default.MusicNote, null, tint = Accent, modifier = Modifier.size(34.dp))
        }
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("ПРИВЕТ!", color = Color(0xFFBFCBD6), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("Пора позаниматься музыкой", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                Text("Сегодняшнее занятие ждёт тебя.", color = Color(0xFFD8E0E7), fontSize = 14.sp)
            }
        }
        Text("Задание на сегодня", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TaskRow("Гамма До мажор", "5 минут")
                HorizontalDivider()
                TaskRow("Этюд", "5 минут")
                HorizontalDivider()
                TaskRow("Изучаемая пьеса", "10 минут")
            }
        }
        Text("Продолжительность занятия", color = Ink, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(10, 15, 20, 30).forEach { value ->
                FilterChip(
                    selected = plannedMinutes == value,
                    onClick = { onMinutesChange(value) },
                    label = { Text("$value мин") }
                )
            }
        }
        Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) {
            Icon(Icons.Default.CameraAlt, null)
            Spacer(Modifier.width(10.dp))
            Text("Начать занятие", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.History, null)
            Spacer(Modifier.width(8.dp))
            Text("История занятий")
        }
        Text(
            "Прототип: видео сохраняется на устройстве. Отправка преподавателю будет подключена на следующем этапе.",
            color = Color.Gray,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun TaskRow(title: String, time: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Medium)
        Text(time, color = Accent, fontSize = 13.sp)
    }
}

@Composable
private fun RecordingScreen(
    plannedMinutes: Int,
    onFinished: (String?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor: Executor = remember { ContextCompat.getMainExecutor(context) }
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionGranted = result[Manifest.permission.CAMERA] == true &&
            result[Manifest.permission.RECORD_AUDIO] == true
    }

    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(plannedMinutes * 60) }
    var outputPath by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showStopConfirm by remember { mutableStateOf(false) }

    fun stopRecording() {
        recording?.stop()
        recording = null
    }

    LaunchedEffect(permissionGranted) {
        if (!permissionGranted) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    LaunchedEffect(isRecording, started) {
        if (isRecording && started) {
            while (secondsLeft > 0 && isRecording) {
                delay(1000)
                secondsLeft -= 1
            }
            if (secondsLeft <= 0 && isRecording) stopRecording()
        }
    }

    DisposableEffect(Unit) {
        onDispose { recording?.stop() }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                if (isRecording) showStopConfirm = true else onBack()
            }) { Text("Назад") }
            Spacer(Modifier.weight(1f))
            Text("ВИДЕОЗАПИСЬ", color = Ink, fontWeight = FontWeight.Bold)
        }

        if (permissionGranted) {
            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { viewContext ->
                    val previewView = PreviewView(viewContext)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(viewContext)
                    cameraProviderFuture.addListener({
                        try {
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = androidx.camera.core.Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            val recorder = Recorder.Builder()
                                .setQualitySelector(QualitySelector.from(Quality.HD))
                                .build()
                            val capture = VideoCapture.withOutput(recorder)
                            videoCapture = capture
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_FRONT_CAMERA,
                                preview,
                                capture
                            )
                        } catch (e: Exception) {
                            error = "Не удалось запустить камеру: ${e.localizedMessage}"
                        }
                    }, executor)
                    previewView
                }
            )
        } else {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Для занятия необходим доступ к камере и микрофону.")
            }
        }

        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (isRecording) "ИДЁТ ЗАПИСЬ" else "ГОТОВНОСТЬ К ЗАПИСИ", color = if (isRecording) Accent else Ink, fontWeight = FontWeight.Bold)
                Text(
                    String.format("%02d:%02d", secondsLeft / 60, secondsLeft % 60),
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
                Text("План: $plannedMinutes минут", color = Color.Gray, fontSize = 12.sp)
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }

        Button(
            onClick = {
                if (!started && permissionGranted && videoCapture != null) {
                    val dir = File(context.filesDir, "practice_videos").apply { mkdirs() }
                    val file = File(dir, "practice_${System.currentTimeMillis()}.mp4")
                    outputPath = file.absolutePath
                    val options = FileOutputOptions.Builder(file).build()
                    recording = videoCapture!!.output
                        .prepareRecording(context, options)
                        .withAudioEnabled()
                        .start(executor) { event ->
                            when (event) {
                                is VideoRecordEvent.Start -> {
                                    isRecording = true
                                    started = true
                                }
                                is VideoRecordEvent.Finalize -> {
                                    isRecording = false
                                    if (event.hasError()) {
                                        error = "Ошибка сохранения видео: ${event.error}"
                                        onFinished(null)
                                    } else {
                                        onFinished(outputPath)
                                    }
                                }
                            }
                        }
                }
            },
            enabled = permissionGranted && videoCapture != null && !started,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) {
            Icon(Icons.Default.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text(if (started) "Запись началась" else "Начать запись")
        }

        OutlinedButton(
            onClick = { showStopConfirm = true },
            enabled = isRecording,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Stop, null)
            Spacer(Modifier.width(8.dp))
            Text("Завершить досрочно")
        }
    }

    if (showStopConfirm) {
        AlertDialog(
            onDismissRequest = { showStopConfirm = false },
            title = { Text("Завершить занятие?") },
            text = { Text("Запись будет остановлена. Занятие отметится как досрочно завершённое.") },
            confirmButton = {
                TextButton(onClick = {
                    showStopConfirm = false
                    stopRecording()
                }) { Text("Завершить") }
            },
            dismissButton = {
                TextButton(onClick = { showStopConfirm = false }) { Text("Продолжить") }
            }
        )
    }
}

@Composable
private fun DoneScreen(path: String?, onHome: () -> Unit, onHistory: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CameraAlt, null, tint = Accent, modifier = Modifier.size(54.dp))
        Spacer(Modifier.height(18.dp))
        Text("Занятие завершено", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Text(
            if (path != null) "Видеозапись сохранена на устройстве." else "Не удалось подтвердить сохранение видео.",
            color = Color.Gray
        )
        Spacer(Modifier.height(8.dp))
        Text("Отправка преподавателю появится после подключения серверной части.", fontSize = 12.sp, color = Color.Gray)
        Spacer(Modifier.height(24.dp))
        Button(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("На главный экран") }
        OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("История занятий") }
    }
}

@Composable
private fun HistoryScreen(videoDirectory: File, onBack: () -> Unit) {
    // Re-read the folder whenever the history screen is entered. Files remain available
    // after the app is closed and reopened because they are stored in internal app storage.
    val videos = remember { videoDirectory.listFiles()?.filter { it.isFile && it.extension.equals("mp4", true) }?.sortedByDescending { it.lastModified() } ?: emptyList() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = onBack) { Text("← Назад") }
        Text("История занятий", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text("Сохранено записей: ${videos.size}", color = Color.Gray, fontSize = 13.sp)
        if (videos.isEmpty()) {
            Text("Пока нет сохранённых занятий.", color = Color.Gray)
        } else {
            videos.forEachIndexed { index, file ->
                Card(shape = RoundedCornerShape(16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CameraAlt, null, tint = Accent, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (index == 0) "Последнее занятие" else "Занятие ${videos.size - index}", fontWeight = FontWeight.Bold, color = Ink)
                            Text(java.text.SimpleDateFormat("dd.MM.yyyy, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(file.lastModified())), color = Color.Gray, fontSize = 12.sp)
                            Text("${file.length() / (1024 * 1024)} МБ", color = Accent, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Text("Записи хранятся во внутренней памяти приложения и пока не отправляются преподавателю.", color = Color.Gray, fontSize = 11.sp)
    }
}
