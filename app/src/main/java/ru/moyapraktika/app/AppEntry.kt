package ru.moyapraktika.app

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
import java.io.File

private val MPGreen = Color(0xFF347B62)
private val MPInk = Color(0xFF20352F)
private val MPPaper = Color(0xFFF6F7F2)
private val MPMuted = Color(0xFF78857F)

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
    var studentName by remember { mutableStateOf("") }
    var studentNotes by remember { mutableStateOf("") }
    var studentLogin by remember { mutableStateOf("") }
    var studentPassword by remember { mutableStateOf("") }
    var deletingStudent by remember { mutableStateOf<MPStudent?>(null) }
    var addStudent by remember { mutableStateOf(false) }
    var credentialText by remember { mutableStateOf("") }
    var credentialLogin by remember { mutableStateOf("") }
    var credentialPassword by remember { mutableStateOf("") }
    var editingStudent by remember { mutableStateOf<MPStudent?>(null) }
    var editName by remember { mutableStateOf("") }
    var editNotes by remember { mutableStateOf("") }
    var editLogin by remember { mutableStateOf("") }
    var editPassword by remember { mutableStateOf("") }
    var assignmentStudent by remember { mutableStateOf<MPStudent?>(null) }
    var assignmentTitle by remember { mutableStateOf("") }
    var assignmentDescription by remember { mutableStateOf("") }
    var videoPath by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        val s = session ?: return
        scope.launch {
            busy = true; error = ""
            try {
                if (s.role == "teacher") students = MPSupabase.students(s)
                assignments = MPSupabase.assignments(s)
            } catch (e: Exception) { error = e.message ?: "Не удалось загрузить данные" }
            busy = false
        }
    }

    LaunchedEffect(session, page) { if (session != null && page != "Запись" && page != "Видео") refresh() }

    MaterialTheme(colorScheme = lightColorScheme(primary = MPGreen, secondary = MPInk, background = MPPaper, surface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = MPPaper) {
            if (session == null) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(26.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(shape = RoundedCornerShape(25.dp), color = MPGreen, modifier = Modifier.size(82.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Piano, null, tint = Color.White, modifier = Modifier.size(43.dp)) }
                    }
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
                            catch (e: Exception) { error = e.message ?: "Не удалось войти" }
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
                RecordingScreen(plannedMinutes = 20, onFinished = { videoPath = it; page = "Видео" }, onBack = { page = "Главная" })
            } else if (page == "Видео") {
                DoneScreen(path = videoPath, onHome = { page = "Главная" }, onHistory = { page = "История" })
            } else if (page == "История") {
                HistoryScreen(videoDirectory = File(context.filesDir, "practice_videos"), onBack = { page = "Главная" })
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                Text(if (session!!.role == "teacher") "Кабинет преподавателя" else "Твоя домашняя практика", color = MPInk, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MPInk)) {
                                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                                        Text(if (session!!.role == "teacher") "УПРАВЛЕНИЕ ЗАНЯТИЯМИ" else "ВРЕМЯ ДЛЯ МУЗЫКИ", color = Color(0xFFB8D2C5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(if (session!!.role == "teacher") "Ваши ученики и их задания" else "Каждый день — маленький шаг вперёд", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                        if (session!!.role == "student") {
                                            Spacer(Modifier.height(12.dp))
                                            Button(onClick = { page = "Запись" }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Videocam, null); Spacer(Modifier.width(8.dp)); Text("Записать занятие") }
                                            TextButton(onClick = { page = "История" }) { Text("Мои видеозаписи", color = Color.White) }
                                        }
                                    }
                                }
                                if (session!!.role == "teacher") {
                                    Text("Ученики: ${students.size}", color = MPInk, fontWeight = FontWeight.Bold)
                                    Button(onClick = { addStudent = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.PersonAdd, null); Spacer(Modifier.width(8.dp)); Text("Добавить ученика") }
                                    Button(onClick = { page = "Задания" }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = MPGreen)) { Icon(Icons.Default.Assignment, null); Spacer(Modifier.width(8.dp)); Text("Назначить домашнее задание") }
                                } else {
                                    Text("Мои задания", color = MPInk, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    if (assignments.isEmpty()) Text("Пока нет назначенных заданий.", color = MPMuted)
                                    assignments.forEach { AssignmentCard(it, false) }
                                }
                            }
                            "Ученики" -> {
                                Text("Мои ученики", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                Button(onClick = { addStudent = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Text("Добавить ученика") }
                                students.forEach { st ->
                                    Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                            Text(st.displayName, color = MPInk, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                            if (st.notes.isNotBlank()) Text(st.notes, color = MPMuted, fontSize = 12.sp)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TextButton(onClick = { editingStudent = st; editName = st.displayName; editNotes = st.notes; editLogin = ""; editPassword = "" }) { Text("Изменить", color = MPGreen) }
                                                TextButton(onClick = { assignmentStudent = st }) { Text("Назначить задание", color = MPGreen) }
                                                TextButton(onClick = { deletingStudent = st }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                                            }
                                        }
                                    }
                                }
                                if (students.isEmpty() && !busy) Text("Пока учеников нет. Добавьте первого ученика.", color = MPMuted)
                            }
                            "Задания" -> {
                                Text("Домашние задания", color = MPInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                students.forEach { st ->
                                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(st.displayName, Modifier.weight(1f), color = MPInk, fontWeight = FontWeight.SemiBold)
                                            TextButton(onClick = { assignmentStudent = st }) { Text("Добавить +") }
                                        }
                                    }
                                }
                                Text("Назначенные задания", color = MPInk, fontWeight = FontWeight.Bold)
                                assignments.forEach { AssignmentCard(it, true) }
                            }
                            else -> Text("Выберите раздел", color = MPInk)
                        }
                        if (busy) CircularProgressIndicator(color = MPGreen, modifier = Modifier.align(Alignment.CenterHorizontally))
                    }
                    NavigationBar(containerColor = Color.White) {
                        val tabs = if (session!!.role == "teacher") listOf("Главная", "Ученики", "Задания") else listOf("Главная", "Задания", "История")
                        val icons = listOf(Icons.Default.Home, Icons.Default.Groups, Icons.Default.Assignment)
                        tabs.forEachIndexed { i, tab ->
                            NavigationBarItem(selected = page == tab, onClick = { page = tab }, icon = { Icon(icons[i], null) }, label = { Text(tab, fontSize = 10.sp) })
                        }
                    }
                }
            }
        }
    }

    if (addStudent && session?.role == "teacher") {
        AlertDialog(onDismissRequest = { addStudent = false }, title = { Text("Новый ученик") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = studentName, onValueChange = { studentName = it }, label = { Text("Имя и фамилия") }, singleLine = true)
                    OutlinedTextField(value = studentNotes, onValueChange = { studentNotes = it }, label = { Text("Примечание (необязательно)") })
                    OutlinedTextField(value = studentLogin, onValueChange = { studentLogin = it }, label = { Text("Логин ученика (необязательно)") }, singleLine = true, placeholder = { Text("Оставьте пустым — создадим автоматически") })
                    OutlinedTextField(value = studentPassword, onValueChange = { studentPassword = it }, label = { Text("Пароль ученика (необязательно)") }, singleLine = true, placeholder = { Text("Придумайте свой, от 8 символов") })
                }
            },
            confirmButton = {
                TextButton(enabled = studentName.trim().length >= 2 && (studentPassword.isBlank() || studentPassword.length >= 8) && !busy, onClick = {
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
        AlertDialog(onDismissRequest = { credentialText = ""; credentialLogin = ""; credentialPassword = "" }, title = { Text("Аккаунт создан") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(credentialText)
                    OutlinedTextField(value = credentialLogin, onValueChange = {}, readOnly = true, label = { Text("Логин") }, singleLine = true, trailingIcon = {
                        IconButton(onClick = { clipboard.setText(AnnotatedString(credentialLogin)) }) { Icon(Icons.Default.ContentCopy, "Скопировать логин") }
                    })
                    OutlinedTextField(value = credentialPassword, onValueChange = {}, readOnly = true, label = { Text("Пароль") }, singleLine = true, trailingIcon = {
                        IconButton(onClick = { clipboard.setText(AnnotatedString(credentialPassword)) }) { Icon(Icons.Default.ContentCopy, "Скопировать пароль") }
                    })
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString("Логин: " + credentialLogin + "\\nПароль: " + credentialPassword)) }, modifier = Modifier.fillMaxWidth()) {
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text("Имя и фамилия") }, singleLine = true)
                    OutlinedTextField(value = editNotes, onValueChange = { editNotes = it }, label = { Text("Примечание") })
                    OutlinedTextField(value = editLogin, onValueChange = { editLogin = it }, label = { Text("Новый логин (необязательно)") }, singleLine = true, placeholder = { Text("Оставьте пустым без изменений") })
                    OutlinedTextField(value = editPassword, onValueChange = { editPassword = it }, label = { Text("Новый пароль (необязательно)") }, singleLine = true, placeholder = { Text("От 8 символов") })
                }
            },
            confirmButton = {
                TextButton(enabled = editName.trim().length >= 2 && editPassword.length != 1 && (editPassword.isBlank() || editPassword.length >= 8) && !busy, onClick = {
                    scope.launch {
                        busy = true; error = ""
                        try {
                            MPSupabase.updateStudent(session!!, editingStudent!!.id, editName.trim(), editNotes.trim(), editLogin.trim(), editPassword)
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
            text = { Text("Будет удалён аккаунт " + deletingStudent!!.displayName + ", его задания и связанные записи. Это действие нельзя отменить.") },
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

    if (assignmentStudent != null && session != null) {
        AlertDialog(onDismissRequest = { assignmentStudent = null }, title = { Text("Новое задание") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ученик: ${assignmentStudent!!.displayName}", color = MPMuted)
                    OutlinedTextField(value = assignmentTitle, onValueChange = { assignmentTitle = it }, label = { Text("Название задания") }, singleLine = true)
                    OutlinedTextField(value = assignmentDescription, onValueChange = { assignmentDescription = it }, label = { Text("Что нужно сделать") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(enabled = assignmentTitle.isNotBlank() && !busy, onClick = {
                    scope.launch {
                        busy = true; error = ""
                        try {
                            MPSupabase.createAssignment(session!!, assignmentStudent!!.id, assignmentTitle.trim(), assignmentDescription.trim(), null)
                            assignmentTitle = ""; assignmentDescription = ""; assignmentStudent = null; refresh()
                        } catch (e: Exception) { error = e.message ?: "Не удалось сохранить задание" }
                        busy = false
                    }
                }) { Text("Назначить") }
            },
            dismissButton = { TextButton(onClick = { assignmentStudent = null }) { Text("Отмена") } })
    }
}

@Composable
private fun AssignmentCard(item: MPAssignment, showStudent: Boolean) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(item.title, color = MPInk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (showStudent && item.studentName.isNotBlank()) Text(item.studentName, color = MPGreen, fontSize = 12.sp)
            if (item.description.isNotBlank()) Text(item.description, color = MPMuted, fontSize = 13.sp)
            if (item.dueDate != null) Text("Срок: ${item.dueDate}", color = MPMuted, fontSize = 11.sp)
        }
    }
}
