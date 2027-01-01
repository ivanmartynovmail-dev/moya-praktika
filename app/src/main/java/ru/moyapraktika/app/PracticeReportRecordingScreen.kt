package ru.moyapraktika.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.ImageCapture.OutputFileOptions
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.camera.view.PreviewView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.random.Random
import kotlin.math.PI
import kotlin.math.sin

private fun createCompletionChime(): AudioTrack {
    val sampleRate = 44100
    val noteSamples = sampleRate * 260 / 1000
    val gapSamples = sampleRate * 45 / 1000
    val frequencies = intArrayOf(523, 659, 784)
    val samples = ShortArray(noteSamples * frequencies.size + gapSamples * (frequencies.size - 1))
    var offset = 0
    frequencies.forEachIndexed { index, frequency ->
        for (i in 0 until noteSamples) {
            val attack = (i / 700f).coerceIn(0f, 1f)
            val release = ((noteSamples - i) / 5000f).coerceIn(0f, 1f)
            val envelope = minOf(attack, release)
            val wave = sin(2.0 * PI * frequency * i / sampleRate)
            samples[offset + i] = (wave * envelope * 4200).toInt().toShort()
        }
        offset += noteSamples
        if (index < frequencies.lastIndex) offset += gapSamples
    }
    val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(samples.size * 2)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()
    track.write(samples, 0, samples.size)
    track.setLoopPoints(0, samples.size, -1)
    track.setVolume(0.35f)
    return track
}

@Composable
internal fun PracticeReportRecordingScreen(
    plannedMinutes: Int,
    testDurationSeconds: Int? = null,
    onFinished: (File, List<MPReportFrame>, Int, Long, Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    var mode by remember { mutableStateOf("audio_photos") }
    var selectedMinutes by remember { mutableIntStateOf(if (plannedMinutes in listOf(10, 15, 20, 30)) plannedMinutes else 20) }
    var audioGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    val previewView = remember { PreviewView(context) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    val frames = remember { mutableStateListOf<MPReportFrame>() }
    var recording by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var completionSignalPlayed by remember { mutableStateOf(false) }
    var completionSignalActive by remember { mutableStateOf(false) }
    var completionDialogVisible by remember { mutableStateOf(false) }
    var pendingFinishedFile by remember { mutableStateOf<File?>(null) }
    var pendingFinishedFrames by remember { mutableStateOf(emptyList<MPReportFrame>()) }
    var pendingFinishedDuration by remember { mutableIntStateOf(0) }
    var pendingFinishedStartedAt by remember { mutableLongStateOf(0L) }
    var pendingFrameCaptures by remember { mutableIntStateOf(0) }
    var finishing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val completionChime = remember { runCatching { createCompletionChime() }.getOrNull() }
    val requiredDurationSeconds = testDurationSeconds ?: selectedMinutes * 60

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        audioGranted = result[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        cameraGranted = result[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(mode) {
        val requested = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (mode == "audio_photos") requested += Manifest.permission.CAMERA
        permissionLauncher.launch(requested.toTypedArray())
    }

    fun stopAndFinish(waitForSignalDismiss: Boolean = false) {
        if (finishing) return
        val active = recorder ?: return
        finishing = true
        try {
            active.stop()
            active.reset()
            active.release()
            recorder = null
            recording = false
            val file = audioFile
            val durationAtStop = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
            if (file != null && file.length() > 0) {
                scope.launch {
                    // CameraX callbacks may still be writing the last snapshot.
                    var waitedMs = 0
                    while (pendingFrameCaptures > 0 && waitedMs < 5000) {
                        delay(100)
                        waitedMs += 100
                    }
                    val duration = durationAtStop
                    if (waitForSignalDismiss) {
                        pendingFinishedFile = file
                        pendingFinishedFrames = frames.toList()
                        pendingFinishedDuration = duration
                        pendingFinishedStartedAt = startedAt
                        completionDialogVisible = true
                    } else {
                        onFinished(file, frames.toList(), duration, startedAt, requiredDurationSeconds)
                    }
                    finishing = false
                }
            } else {
                completionSignalActive = false
                completionChime?.let { it.pause(); it.flush(); it.reloadStaticData() }
                finishing = false
                error = "Не удалось сохранить аудиозапись."
            }
        } catch (e: Exception) {
            completionSignalActive = false
            completionChime?.let { it.pause(); it.flush(); it.reloadStaticData() }
            recording = false
            runCatching { active.release() }
            recorder = null
            finishing = false
            error = "Ошибка завершения записи: ${e.localizedMessage}"
        }
    }


    LaunchedEffect(mode, cameraGranted) {
        if (mode == "audio_photos" && cameraGranted) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, capture)
                    imageCapture = capture
                }.onFailure { error = "Не удалось подключить фронтальную камеру: ${it.localizedMessage}" }
            }, executor)
        } else {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            imageCapture = null
        }
    }

    DisposableEffect(completionChime) {
        onDispose { completionChime?.let { runCatching { it.stop(); it.release() } } }
    }

    LaunchedEffect(completionSignalActive) {
        if (completionSignalActive) runCatching { completionChime?.play() }
        else completionChime?.let { runCatching { it.pause(); it.flush(); it.reloadStaticData() } }
    }

    LaunchedEffect(recording) {
        if (recording) {
            while (recording) {
                delay(1000)
                seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                if (seconds >= requiredDurationSeconds && !completionSignalPlayed) {
                    completionSignalPlayed = true
                    completionSignalActive = true
                    stopAndFinish(waitForSignalDismiss = true)
                }
            }
        }
    }

    // Frames are captured at variable intervals (10–20 seconds), not on a visible fixed cadence.
    LaunchedEffect(recording, mode, imageCapture) {
        if (recording && mode == "audio_photos") {
            while (recording) {
                delay(Random.nextLong(10_000L, 20_001L))
                val capture = imageCapture ?: continue
                val capturedAt = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                val dir = File(context.filesDir, "practice_reports").apply { mkdirs() }
                val frameFile = File(dir, "frame_${System.currentTimeMillis()}.jpg")
                pendingFrameCaptures += 1
                try {
                    capture.takePicture(OutputFileOptions.Builder(frameFile).build(), executor, object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                            frames.add(MPReportFrame(frameFile, capturedAt))
                            pendingFrameCaptures = (pendingFrameCaptures - 1).coerceAtLeast(0)
                        }
                        override fun onError(exception: ImageCaptureException) {
                            pendingFrameCaptures = (pendingFrameCaptures - 1).coerceAtLeast(0)
                            error = "Не удалось сделать фотокадр: ${exception.message}"
                        }
                    })
                } catch (e: Exception) {
                    pendingFrameCaptures = (pendingFrameCaptures - 1).coerceAtLeast(0)
                    error = "Не удалось сделать фотокадр: ${e.localizedMessage}"
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder?.let { runCatching { it.stop() }; runCatching { it.release() } }
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(enabled = !finishing && !completionDialogVisible, onClick = { if (recording) stopAndFinish() else onBack() }) { Text("← Назад") }
        Text("Отчёт о занятии", style = MaterialTheme.typography.headlineSmall)
        Text(if (testDurationSeconds != null) "Тестовый режим: занятие длится 5 секунд." else "Выберите длительность практики и формат отчёта.")
        if (testDurationSeconds == null) {
            Text("Продолжительность занятия", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30).forEach { minutes ->
                    FilterChip(selected = selectedMinutes == minutes, onClick = { if (!recording) selectedMinutes = minutes }, label = { Text("$minutes мин") }, enabled = !recording, modifier = Modifier.weight(1f))
                }
            }
        }
        Button(
            onClick = {
                if (!audioGranted || (mode == "audio_photos" && !cameraGranted)) {
                    val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (mode == "audio_photos") permissions += Manifest.permission.CAMERA
                    permissionLauncher.launch(permissions.toTypedArray())
                    return@Button
                }
                if (!recording) {
                    try {
                        val dir = File(context.filesDir, "practice_reports").apply { mkdirs() }
                        val file = File(dir, "audio_${System.currentTimeMillis()}.m4a")
                        val audio = if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
                        audio.setAudioSource(MediaRecorder.AudioSource.MIC)
                        audio.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                        audio.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                        audio.setAudioEncodingBitRate(64000)
                        audio.setAudioSamplingRate(22050)
                        audio.setOutputFile(file.absolutePath)
                        audio.prepare()
                        audio.start()
                        audioFile = file
                        frames.clear()
                        seconds = 0
                        completionSignalPlayed = false
                        completionSignalActive = false
                        completionDialogVisible = false
                        pendingFinishedFile = null
                        pendingFrameCaptures = 0
                        finishing = false
                        startedAt = System.currentTimeMillis()
                        recorder = audio
                        recording = true
                    } catch (e: Exception) { error = "Не удалось начать запись: ${e.localizedMessage}" }
                } else stopAndFinish()
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            enabled = !finishing && (audioGranted && (mode == "audio" || (cameraGranted && imageCapture != null)) || recording)
        ) {
            Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, null)
            Spacer(Modifier.width(8.dp))
            Text(if (recording) "Завершить занятие" else "Начать запись")
        }
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == "audio_photos", onClick = { if (!recording) mode = "audio_photos" })
                    Column(Modifier.weight(1f)) {
                        Text("Аудио + фотокадры", style = MaterialTheme.typography.titleMedium)
                        Text("Записывается звук и делаются фотокадры фронтальной камерой.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == "audio", onClick = { if (!recording) mode = "audio" })
                    Column(Modifier.weight(1f)) {
                        Text("Только аудио", style = MaterialTheme.typography.titleMedium)
                        Text("Только звук, без включения камеры.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (mode == "audio_photos" && cameraGranted) {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().height(220.dp))
                }
            }
        }
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Mic, null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Text(when { finishing -> "Сохраняем последние фотокадры…"; recording -> "Идёт запись"; else -> "Готово к записи" }, style = MaterialTheme.typography.titleLarge)
                Text(String.format("%02d:%02d", seconds / 60, seconds % 60), style = MaterialTheme.typography.displaySmall)
                Text(if (testDurationSeconds != null) "План: 5 секунд · фотокадров: ${frames.size}" else "План: $selectedMinutes минут · фотокадров: ${frames.size}", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)

    }

    if (completionDialogVisible) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Время занятия завершено") },
            text = { Text("Занятие сохранено. Сигнал будет звучать, пока вы его не выключите.") },
            confirmButton = {
                Button(onClick = {
                    completionSignalActive = false
                    runCatching { completionChime?.let { it.pause(); it.flush(); it.reloadStaticData() } }
                    completionDialogVisible = false
                    val file = pendingFinishedFile
                    if (file != null) {
                        onFinished(
                            file,
                            pendingFinishedFrames,
                            pendingFinishedDuration,
                            pendingFinishedStartedAt,
                            requiredDurationSeconds
                        )
                    }
                    pendingFinishedFile = null
                }) {
                    Text("Выключить сигнал и продолжить")
                }
            }
        )
    }
}
