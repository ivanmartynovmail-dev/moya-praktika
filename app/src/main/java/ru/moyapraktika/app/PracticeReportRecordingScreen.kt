package ru.moyapraktika.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageCapture.OutputFileOptions
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import java.io.File

@Composable
internal fun PracticeReportRecordingScreen(
    plannedMinutes: Int,
    onFinished: (File, List<MPReportFrame>, Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { ContextCompat.getMainExecutor(context) }
    var mode by remember { mutableStateOf("audio_photos") }
    var audioGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFile by remember { mutableStateOf<File?>(null) }
    val frames = remember { mutableStateListOf<MPReportFrame>() }
    var recording by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var seconds by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        audioGranted = result[Manifest.permission.RECORD_AUDIO] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        cameraGranted = result[Manifest.permission.CAMERA] == true || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(mode) {
        val requested = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (mode == "audio_photos") requested += Manifest.permission.CAMERA
        permissionLauncher.launch(requested.toTypedArray())
    }

    LaunchedEffect(mode, cameraGranted) {
        if (mode == "audio_photos" && cameraGranted) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                runCatching {
                    val provider = future.get()
                    val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, capture)
                    imageCapture = capture
                }.onFailure { error = "Не удалось подключить фронтальную камеру: ${it.localizedMessage}" }
            }, executor)
        } else {
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
            imageCapture = null
        }
    }

    fun stopAndFinish() {
        val active = recorder ?: return
        try {
            active.stop()
            active.reset()
            active.release()
            recorder = null
            recording = false
            val file = audioFile
            if (file != null && file.length() > 0) onFinished(file, frames.toList(), ((System.currentTimeMillis() - startedAt) / 1000).toInt())
            else error = "Не удалось сохранить аудиозапись."
        } catch (e: Exception) {
            recording = false
            runCatching { active.release() }
            recorder = null
            error = "Ошибка завершения записи: ${e.localizedMessage}"
        }
    }

    LaunchedEffect(recording, mode) {
        if (recording) {
            while (recording) {
                delay(1000)
                seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                if (mode == "audio_photos" && seconds > 0 && seconds % 15 == 0) {
                    val capture = imageCapture
                    if (capture != null) {
                        val dir = File(context.filesDir, "practice_reports").apply { mkdirs() }
                        val frameFile = File(dir, "frame_${System.currentTimeMillis()}.jpg")
                        capture.takePicture(OutputFileOptions.Builder(frameFile).build(), executor, object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                frames.add(MPReportFrame(frameFile, seconds))
                            }
                            override fun onError(exception: ImageCaptureException) { error = "Не удалось сделать фотокадр: ${exception.message}" }
                        })
                    }
                }
                if (seconds >= plannedMinutes * 60) stopAndFinish()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder?.let { runCatching { it.stop() }; runCatching { it.release() } }
            runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        }
    }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TextButton(onClick = { if (recording) stopAndFinish() else onBack() }) { Text("← Назад") }
        Text("Отчёт о занятии", style = MaterialTheme.typography.headlineSmall)
        Text("Выберите, что отправить преподавателю.")
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = mode == "audio_photos", onClick = { if (!recording) mode = "audio_photos" })
                    Column(Modifier.weight(1f)) {
                        Text("Аудио + фотокадры", style = MaterialTheme.typography.titleMedium)
                        Text("Полная запись звука и снимок фронтальной камеры каждые 15 секунд.", style = MaterialTheme.typography.bodySmall)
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
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Mic, null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Text(if (recording) "Идёт запись" else "Готово к записи", style = MaterialTheme.typography.titleLarge)
                Text(String.format("%02d:%02d", seconds / 60, seconds % 60), style = MaterialTheme.typography.displaySmall)
                Text("План: $plannedMinutes минут · фотокадров: ${frames.size}", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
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
                        startedAt = System.currentTimeMillis()
                        recorder = audio
                        recording = true
                    } catch (e: Exception) { error = "Не удалось начать запись: ${e.localizedMessage}" }
                } else stopAndFinish()
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            enabled = audioGranted && (mode == "audio" || (cameraGranted && imageCapture != null)) || recording
        ) {
            Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, null)
            Spacer(Modifier.width(8.dp))
            Text(if (recording) "Завершить занятие" else "Начать запись")
        }
        Text("Аудио записывается непрерывно. Фотокадры сохраняются отдельно и отправляются вместе со звуком.", style = MaterialTheme.typography.bodySmall)
    }
}
