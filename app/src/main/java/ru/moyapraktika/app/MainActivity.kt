package ru.moyapraktika.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.MediaController
import android.widget.VideoView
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
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.BarChart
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
        setContent { AppEntry() }
    }
}

@Composable
private fun MoyaPraktikaApp() {
    val context = LocalContext.current
    var cloudStatus by remember { mutableStateOf("Проверяем облако…") }
    LaunchedEffect(Unit) {
        cloudStatus = if (SupabaseConfig.checkConnection().isSuccess) {
            "Облако подключено"
        } else {
            "Нет связи с облаком"
        }
    }
    val videoDirectory = remember { File(context.filesDir, "practice_videos") }
    var page by remember { mutableStateOf(AppPage.HOME) }
    var selectedDate by remember { mutableStateOf(java.time.LocalDate.now()) }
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
                    cloudStatus = cloudStatus,
                    plannedMinutes = plannedMinutes,
                    onMinutesChange = { plannedMinutes = it },
                    onStart = { page = AppPage.RECORD },
                    onHistory = { page = AppPage.HISTORY },
                    onCalendar = { page = AppPage.CALENDAR },
                    onStats = { page = AppPage.STATS },
                    onSelectDate = { selectedDate = it }
                )
                AppPage.CALENDAR -> CalendarScreen(selectedDate = selectedDate, onSelectDate = { selectedDate = it }, onBack = { page = AppPage.HOME })
                AppPage.STATS -> StatsScreen(videoDirectory = videoDirectory, onBack = { page = AppPage.HOME })
                AppPage.RECORD -> RecordingScreen(
                    plannedMinutes = plannedMinutes,
                    onFinished = { path, _ ->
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

private enum class AppPage { HOME, CALENDAR, STATS, RECORD, DONE, HISTORY }

@Composable
private fun HomeScreen(
    cloudStatus: String,
    plannedMinutes: Int, onMinutesChange: (Int) -> Unit, onStart: () -> Unit,
    onHistory: () -> Unit, onCalendar: () -> Unit, onStats: () -> Unit,
    onSelectDate: (java.time.LocalDate) -> Unit
) {
    val today = java.time.LocalDate.now()
    Column(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("МОЯ ПРАКТИКА", fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                    Text("Твой музыкальный дневник", color = Color(0xFF78838B), fontSize = 13.sp)
                    Text("● $cloudStatus", color = if (cloudStatus == "Облако подключено") Accent else Color(0xFF89939A), fontSize = 11.sp)
                }
                Surface(shape = RoundedCornerShape(15.dp), color = Color(0xFFE2EEE8), modifier = Modifier.size(46.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Accent, modifier = Modifier.size(27.dp)) }
                }
            }
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
                Column(Modifier.fillMaxWidth().padding(21.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(today.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("ru"))).uppercase(), color = Color(0xFFB7D2C7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Время для музыки", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Небольшая практика каждый день — большой шаг вперёд.", color = Color(0xFFD8E1E5), fontSize = 13.sp)
                    Spacer(Modifier.height(3.dp))
                    Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(15.dp), colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                        Icon(Icons.Default.PlayArrow, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Начать занятие", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("На этой неделе", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onCalendar) { Text("Весь календарь", color = Accent) }
            }
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 15.dp, horizontal = 7.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val monday = today.with(java.time.DayOfWeek.MONDAY)
                    repeat(7) { i ->
                        val date = monday.plusDays(i.toLong())
                        val chosen = date == today
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("ru")).take(2).uppercase(), color = Color(0xFF89939A), fontSize = 10.sp)
                            Spacer(Modifier.height(8.dp))
                            Surface(shape = RoundedCornerShape(12.dp), color = if (chosen) Accent else Color.Transparent, modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) { Text(date.dayOfMonth.toString(), color = if (chosen) Color.White else Ink, fontWeight = FontWeight.SemiBold) }
                            }
                            Spacer(Modifier.height(5.dp))
                            Box(Modifier.size(4.dp).background(if (chosen) Accent else Color(0xFFE4E8E5), RoundedCornerShape(4.dp)))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("План занятия", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("На сегодня", color = Color(0xFF89939A), fontSize = 12.sp)
            }
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    TaskRow("Гамма и упражнения", "5 мин")
                    HorizontalDivider(color = Color(0xFFEDF0ED))
                    TaskRow("Этюд", "5 мин")
                    HorizontalDivider(color = Color(0xFFEDF0ED))
                    TaskRow("Работа над пьесой", "10 мин")
                }
            }
            Text("Сколько планируешь заниматься?", color = Ink, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30).forEach { value -> FilterChip(selected = plannedMinutes == value, onClick = { onMinutesChange(value) }, label = { Text("$value мин") }) }
            }
        }
        NavigationBar(containerColor = Color.White, tonalElevation = 4.dp) {
            NavigationBarItem(selected = true, onClick = {}, icon = { Icon(Icons.Default.MusicNote, null) }, label = { Text("Главная") })
            NavigationBarItem(selected = false, onClick = onCalendar, icon = { Icon(Icons.Default.CalendarToday, null) }, label = { Text("Календарь") })
            NavigationBarItem(selected = false, onClick = onStats, icon = { Icon(Icons.Default.BarChart, null) }, label = { Text("Прогресс") })
            NavigationBarItem(selected = false, onClick = onHistory, icon = { Icon(Icons.Default.History, null) }, label = { Text("История") })
        }
    }
}

@Composable
private fun CalendarScreen(selectedDate: java.time.LocalDate, onSelectDate: (java.time.LocalDate) -> Unit, onBack: () -> Unit) {
    val month = selectedDate.withDayOfMonth(1)
    val days = month.lengthOfMonth()
    val offset = (month.dayOfWeek.value + 6) % 7
    Column(Modifier.fillMaxSize().background(Paper).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TextButton(onClick = onBack) { Text("← На главную", color = Accent) }
        Text("Календарь", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Ink)
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(month.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("ru")).replaceFirstChar { it.uppercase() } + " " + month.year, Modifier.weight(1f), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { onSelectDate(selectedDate.minusMonths(1)) }) { Text("‹") }
                    TextButton(onClick = { onSelectDate(selectedDate.plusMonths(1)) }) { Text("›") }
                }
                Row { listOf("ПН","ВТ","СР","ЧТ","ПТ","СБ","ВС").forEach { Text(it, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color.Gray, fontSize = 11.sp) } }
                val cells = ((offset + days + 6) / 7) * 7
                for (week in 0 until cells / 7) {
                    Row {
                        for (dayCol in 0..6) {
                            val day = week * 7 + dayCol - offset + 1
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp).then(if (day in 1..days && selectedDate.dayOfMonth == day) Modifier.background(Accent, RoundedCornerShape(12.dp)) else Modifier), contentAlignment = Alignment.Center) {
                                if (day in 1..days) TextButton(onClick = { onSelectDate(month.withDayOfMonth(day)) }, contentPadding = PaddingValues(0.dp)) {
                                    Text(day.toString(), color = if (selectedDate.dayOfMonth == day) Color.White else Ink)
                                }
                            }
                        }
                    }
                }
            }
        }
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(selectedDate.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale("ru"))), color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("Домашняя практика", color = Accent, fontWeight = FontWeight.Medium)
                Text("Здесь будут отображаться занятия и задания, назначенные преподавателем.", color = Color.Gray, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun StatsScreen(videoDirectory: File, onBack: () -> Unit) {
    val videos = videoDirectory.listFiles()?.filter { it.isFile && it.extension.equals("mp4", true) } ?: emptyList()
    Column(Modifier.fillMaxSize().background(Paper).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        TextButton(onClick = onBack) { Text("← На главную", color = Accent) }
        Text("Мой прогресс", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Ink)
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
            Column(Modifier.padding(22.dp)) {
                Text("СОХРАНЁННЫЕ ЗАНЯТИЯ", color = Color(0xFFB7D2C7), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(videos.size.toString(), color = Color.White, fontSize = 42.sp, fontWeight = FontWeight.Bold)
                Text("видеозаписей на этом устройстве", color = Color(0xFFD8E1E5), fontSize = 13.sp)
            }
        }
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Регулярность занятий", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("Записывай домашние занятия, чтобы постепенно видеть свою историю и прогресс.", color = Color.Gray, fontSize = 14.sp)
                Text("Подробная статистика по времени и заданиям появится после подключения учётных записей и синхронизации.", color = Color.Gray, fontSize = 12.sp)
            }
        }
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
internal fun RecordingScreen(
    plannedMinutes: Int,
    onFinished: (String?, Int) -> Unit,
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
    var recordingStartedAtMillis by remember { mutableLongStateOf(0L) }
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
                                .setQualitySelector(QualitySelector.from(Quality.SD, QualitySelector.FALLBACK_STRATEGY_LOWER_QUALITY))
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
                                    recordingStartedAtMillis = System.currentTimeMillis()
                                    isRecording = true
                                    started = true
                                }
                                is VideoRecordEvent.Finalize -> {
                                    isRecording = false
                                    val durationSeconds = if (recordingStartedAtMillis > 0) {
                                        ((System.currentTimeMillis() - recordingStartedAtMillis) / 1000).coerceAtLeast(0).toInt()
                                    } else 0
                                    if (event.hasError()) {
                                        error = "Ошибка сохранения видео: ${event.error}"
                                        onFinished(null, 0)
                                    } else {
                                        onFinished(outputPath, durationSeconds)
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
internal fun DoneScreen(
    path: String?,
    onHome: () -> Unit,
    onHistory: () -> Unit,
    onUpload: (() -> Unit)? = null,
    uploading: Boolean = false,
    uploadMessage: String = ""
) {
    var preview by remember(path) { mutableStateOf<VideoView?>(null) }
    DisposableEffect(path) {
        onDispose { preview?.stopPlayback() }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CameraAlt, null, tint = Accent, modifier = Modifier.size(54.dp))
        Text("Занятие завершено", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink)
        Text(
            if (path != null) "Видеозапись сохранена на устройстве." else "Не удалось подтвердить сохранение видео.",
            color = Color.Gray
        )
        if (path != null) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(240.dp),
                factory = { viewContext ->
                    VideoView(viewContext).also { view ->
                        preview = view
                        view.setMediaController(MediaController(viewContext))
                        view.setVideoPath(path)
                    }
                }
            )
        }
        if (onUpload != null) {
            Button(
                onClick = onUpload,
                enabled = path != null && !uploading && uploadMessage != "Видео отправлено преподавателю.",
                modifier = Modifier.fillMaxWidth()
            ) {
                if (uploading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White)
                else Text(if (uploadMessage == "Видео отправлено преподавателю.") "Видео отправлено" else "Отправить преподавателю")
            }
            if (uploadMessage.isNotBlank()) {
                Text(
                    uploadMessage,
                    color = if (uploadMessage == "Видео отправлено преподавателю.") Accent else MaterialTheme.colorScheme.error
                )
            }
        }
        Button(onClick = onHome, modifier = Modifier.fillMaxWidth()) { Text("На главный экран") }
        OutlinedButton(onClick = onHistory, modifier = Modifier.fillMaxWidth()) { Text("История занятий") }
    }
}

@Composable
internal fun HistoryScreen(videoDirectory: File, onBack: () -> Unit) {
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
