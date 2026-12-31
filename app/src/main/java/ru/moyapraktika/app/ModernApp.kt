package ru.moyapraktika.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import java.io.File

private val Green = Color(0xFF347B62)
private val Ink = Color(0xFF20352F)
private val Paper = Color(0xFFF6F7F2)
private val Muted = Color(0xFF78857F)

@Composable
fun ModernMoyaApp() {
    val context = LocalContext.current
    var role by remember { mutableStateOf("") }
    var lastVideoPath by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf("Главная") }
    var name by remember { mutableStateOf("") }
    var students by remember { mutableStateOf(listOf("Алина Петрова", "Михаил Соколов", "София Иванова")) }
    var addDialog by remember { mutableStateOf(false) }
    var cloud by remember { mutableStateOf("Проверяем облако…") }
    LaunchedEffect(Unit) { cloud = if (SupabaseConfig.checkConnection().isSuccess) "Облако подключено" else "Нет связи с облаком" }
    MaterialTheme(colorScheme = lightColorScheme(primary = Green, secondary = Ink, background = Paper, surface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = Paper) {
            if (role == "Ученик" && page == "Запись") {
                RecordingScreen(
                    plannedMinutes = 20,
                    onFinished = { path, _ ->
                        lastVideoPath = path
                        page = if (path != null) "Запись завершена" else "Главная"
                    },
                    onBack = { page = "Главная" }
                )
            } else if (role == "Ученик" && page == "Запись завершена") {
                DoneScreen(
                    path = lastVideoPath,
                    onHome = { page = "Главная" },
                    onHistory = { page = "История" }
                )
            } else if (role == "Ученик" && page == "История") {
                HistoryScreen(
                    videoDirectory = File(context.filesDir, "practice_videos"),
                    onBack = { page = "Главная" }
                )
            } else if (role.isEmpty()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Surface(shape = RoundedCornerShape(28.dp), color = Green, modifier = Modifier.size(90.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Piano, null, tint = Color.White, modifier = Modifier.size(48.dp)) }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text("МОЯ ПРАКТИКА", fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
                    Text("Музыка начинается с регулярных занятий", color = Muted)
                    Spacer(Modifier.height(34.dp))
                    Text("Выберите свой кабинет", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Spacer(Modifier.height(16.dp))
                    RoleTile("Я преподаватель", "Ученики, задания и статистика", Icons.Default.School) { role = "Преподаватель" }
                    Spacer(Modifier.height(12.dp))
                    RoleTile("Я ученик или родитель", "Домашняя практика и прогресс", Icons.Default.Person) { role = "Ученик" }
                    Spacer(Modifier.height(25.dp))
                    Text(cloud, color = Green, fontSize = 12.sp)
                    Text("Первый этап обновления интерфейса", color = Muted, fontSize = 11.sp)
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(13.dp), color = Green, modifier = Modifier.size(42.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Color.White) }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("МОЯ ПРАКТИКА", color = Ink, fontWeight = FontWeight.ExtraBold)
                            Text("Кабинет " + role.lowercase(), color = Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { role = ""; page = "Главная" }) { Icon(Icons.Default.SwapHoriz, "Сменить кабинет", tint = Green) }
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(15.dp)) {
                        when (page) {
                            "Главная" -> {
                                Text(if (role == "Преподаватель") "Добрый день!" else "Привет, музыкант!", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text(if (role == "Преподаватель") "Ваше пространство для работы с учениками." else "Каждое занятие приближает к цели.", color = Muted)
                                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
                                    Column(Modifier.padding(21.dp)) {
                                        Text(if (role == "Преподаватель") "КАБИНЕТ ПРЕПОДАВАТЕЛЯ" else "ТВОЯ ПРАКТИКА", color = Color(0xFFB8D2C5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text(if (role == "Преподаватель") "Всё для музыкального роста учеников" else "Сегодня — время музыки", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(8.dp))
                                        Text(cloud, color = Color(0xFFD8E4DE), fontSize = 12.sp)
                                        if (role == "Ученик") {
                                            Spacer(Modifier.height(12.dp))
                                            Button(onClick = { page = "Запись" }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Videocam, null); Spacer(Modifier.width(8.dp)); Text("Записать занятие") }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                    SmallMetric("Ученики", if (role == "Преподаватель") students.size.toString() else "—", Modifier.weight(1f))
                                    SmallMetric("Занятия", "—", Modifier.weight(1f))
                                    SmallMetric("Минуты", "—", Modifier.weight(1f))
                                }
                                Text("Быстрый доступ", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Tile("Ученики", "Карточки и управление доступом", Icons.Default.Groups) { page = "Ученики" }
                                Tile("Домашние задания", "Пьесы, упражнения и сроки", Icons.Default.Assignment) { page = "Задания" }
                                Tile("Статистика", "Регулярность и динамика занятий", Icons.Default.Insights) { page = "Статистика" }
                            }
                            "Ученики" -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Мои ученики", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                                    FilledTonalButton(onClick = { addDialog = true }) { Icon(Icons.Default.Add, null); Text("Добавить") }
                                }
                                students.forEach { student ->
                                    Card(shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                        Row(Modifier.fillMaxWidth().padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(shape = CircleShape, color = Color(0xFFEAF2ED), modifier = Modifier.size(42.dp)) { Box(contentAlignment = Alignment.Center) { Text(student.take(1), color = Green, fontWeight = FontWeight.Bold) } }
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) { Text(student, color = Ink, fontWeight = FontWeight.Bold); Text("Карточка ученика", color = Muted, fontSize = 11.sp) }
                                            Icon(Icons.Default.ChevronRight, null, tint = Green)
                                        }
                                    }
                                }
                                Text("Пока это локальные демонстрационные карточки. Позже они будут связаны с аккаунтами учеников в облаке.", color = Muted, fontSize = 12.sp)
                            }
                            "Задания" -> {
                                Text(if (role == "Преподаватель") "Домашние задания" else "Мои задания", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
                                listOf("Гамма и упражнения", "Работа над этюдом", "Пьеса из текущей программы").forEach { task ->
                                    Tile(task, if (role == "Преподаватель") "Пример задания — пока не опубликовано" else "Ожидает назначения преподавателем", Icons.Default.MusicNote) {}
                                }
                                Text("Это примеры интерфейса, реальные задания подключим к базе данных.", color = Muted, fontSize = 12.sp)
                            }
                            "Статистика" -> {
                                Text(if (role == "Преподаватель") "Статистика учеников" else "Мой прогресс", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Ink)) {
                                    Column(Modifier.padding(20.dp)) {
                                        Text("АНАЛИТИКА", color = Color(0xFFB8D2C5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text("Пока нет данных", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                                        Text("Показатели появятся после регистрации пользователей и синхронизации занятий.", color = Color(0xFFD8E4DE), fontSize = 13.sp)
                                    }
                                }
                                listOf("Время домашней практики", "Количество занятий", "Регулярность по неделям", "Выполнение заданий").forEach { Tile(it, "Будет рассчитываться автоматически", Icons.Default.Insights) {} }
                            }
                            "Запись" -> {
                                Text("Запись занятия", fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Ink)
                                Text("Камера и сохранение видео будут подключены к этому обновлённому экрану следующим шагом.", color = Muted)
                            }
                            else -> Text("Раздел", color = Ink)
                        }
                    }
                    NavigationBar(containerColor = Color.White) {
                        val tabs = if (role == "Преподаватель") listOf("Главная", "Ученики", "Задания", "Статистика") else listOf("Главная", "Задания", "Запись", "Статистика")
                        val tabIcons = listOf(Icons.Default.Home, Icons.Default.Groups, Icons.Default.Assignment, Icons.Default.Insights)
                        tabs.forEachIndexed { index, tab ->
                            NavigationBarItem(selected = page == tab, onClick = { page = tab }, icon = { Icon(tabIcons[index], null) }, label = { Text(tab, fontSize = 10.sp) })
                        }
                    }
                }
                if (addDialog) {
                    AlertDialog(onDismissRequest = { addDialog = false }, title = { Text("Новый ученик") },
                        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Имя и фамилия") }, singleLine = true) },
                        confirmButton = { TextButton(onClick = { if (name.isNotBlank()) students = students + name.trim(); name = ""; addDialog = false }) { Text("Добавить") } },
                        dismissButton = { TextButton(onClick = { addDialog = false }) { Text("Отмена") } })
                }
            }
        }
    }
}

@Composable
private fun RoleTile(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Green, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(subtitle, color = Muted, fontSize = 12.sp) }
            Icon(Icons.Default.ChevronRight, null, tint = Green)
        }
    }
}

@Composable
private fun Tile(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(17.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Green, modifier = Modifier.size(27.dp))
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) { Text(title, color = Ink, fontWeight = FontWeight.Bold); Text(subtitle, color = Muted, fontSize = 11.sp) }
            Icon(Icons.Default.ChevronRight, null, tint = Muted)
        }
    }
}

@Composable
private fun SmallMetric(label: String, value: String, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(12.dp)) { Text(value, color = Green, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text(label, color = Muted, fontSize = 10.sp) }
    }
}
