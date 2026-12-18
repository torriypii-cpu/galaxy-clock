package jp.fugu.galaxyclock

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

private val Lime = Color(0xFFA8E64A)
private val Back = Color(0xFF101020)
private val Card = Color(0xFF282832)
private val Muted = Color(0xFFAAAAB4)
private val weekNames = listOf("日", "月", "火", "水", "木", "金", "土")

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlarmNotifications.createChannel(this)
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Lime, background = Back, surface = Card)) {
                ClockApp(
                    onExactAlarmNeeded = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AlarmScheduler.exactAllowed(this)) {
                            runCatching {
                                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:$packageName")))
                            }
                        }
                    }
                )
            }
        }
        lifecycleScope.launch { delay(400); AlarmScheduler.rescheduleAll(this@MainActivity) }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { AlarmScheduler.rescheduleAll(this@MainActivity) }
    }
}

private fun audioDisplayName(context: android.content.Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "選択した音声ファイル"
}

private fun keepAudioPermission(context: android.content.Context, uri: Uri) {
    runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
}

@Composable
private fun ClockApp(onExactAlarmNeeded: () -> Unit) {
    val context = LocalContext.current
    var timerSoundUri by remember { mutableStateOf(ClockData.timerSoundUri(context)) }
    var timerSoundName by remember { mutableStateOf(ClockData.timerSoundName(context)) }
    val timerSoundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            keepAudioPermission(context, uri)
            timerSoundUri = uri.toString()
            timerSoundName = audioDisplayName(context, uri)
            ClockData.setTimerSound(context, timerSoundUri, timerSoundName)
        }
    }
    var tab by remember { mutableStateOf(0) }
    var alarms by remember { mutableStateOf(ClockData.getAlarms(context)) }
    var editing by remember { mutableStateOf<AlarmItem?>(null) }
    var showNew by remember { mutableStateOf(false) }
    var endAt by remember { mutableLongStateOf(ClockData.timerEnd(context)) }
    var remaining by remember { mutableLongStateOf(max(0L, endAt - System.currentTimeMillis())) }
    var running by remember { mutableStateOf(endAt > System.currentTimeMillis()) }
    var hours by remember { mutableStateOf("00") }
    var minutes by remember { mutableStateOf("00") }
    var seconds by remember { mutableStateOf("00") }

    LaunchedEffect(running, endAt) {
        while (running) {
            remaining = max(0L, endAt - System.currentTimeMillis())
            if (remaining <= 0L) running = false
            delay(250)
        }
    }
    LaunchedEffect(Unit) {
        if (endAt > System.currentTimeMillis()) {
            remaining = endAt - System.currentTimeMillis()
            running = true
        } else if (endAt != 0L) {
            endAt = 0L
            ClockData.clearTimerEnd(context)
        }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF141326), Back, Color(0xFF08080E))))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(18.dp))
            Text(if (tab == 0) "アラーム" else "タイマー", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(if (tab == 0) "次の予定を、ここで管理" else "時間をセットしてカウントダウン", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))

            if (tab == 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text("＋", color = Lime, fontSize = 35.sp, modifier = Modifier.clickable { showNew = true }.padding(horizontal = 12.dp))
                }
                if (alarms.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("アラームはまだないで\n＋から追加してな", color = Muted, textAlign = TextAlign.Center, lineHeight = 25.sp)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                        items(alarms, key = { it.id }) { alarm ->
                            AlarmCard(alarm = alarm,
                                onToggle = { enabled ->
                                    val updated = alarms.map { if (it.id == alarm.id) it.copy(enabled = enabled) else it }
                                    alarms = updated; ClockData.saveAlarms(context, updated)
                                    if (enabled) { onExactAlarmNeeded(); AlarmScheduler.scheduleAlarm(context, alarm.copy(enabled = true)) }
                                    else AlarmScheduler.cancelAlarm(context, alarm)
                                },
                                onEdit = { editing = alarm },
                                onDelete = {
                                    AlarmScheduler.cancelAlarm(context, alarm)
                                    alarms = alarms.filterNot { it.id == alarm.id }; ClockData.saveAlarms(context, alarms)
                                })
                        }
                    }
                }
            } else {
                TimerPanel(
                    hours = hours, minutes = minutes, seconds = seconds,
                    onHours = { hours = it }, onMinutes = { minutes = it }, onSeconds = { seconds = it },
                    remaining = remaining, running = running,
                    timerSoundName = timerSoundName,
                    onChooseSound = { timerSoundPicker.launch(arrayOf("audio/*")) },
                    onResetSound = {
                        timerSoundUri = null; timerSoundName = "端末の既定音"
                        ClockData.setTimerSound(context, null, timerSoundName)
                    },
                    onPreset = { h, m, s -> if (!running) { hours = h; minutes = m; seconds = s } },
                    onStart = {
                        if (!running) {
                            val total = (hours.toLongOrNull() ?: 0) * 3600 + (minutes.toLongOrNull() ?: 0) * 60 + (seconds.toLongOrNull() ?: 0)
                            if (total > 0) {
                                onExactAlarmNeeded()
                                endAt = System.currentTimeMillis() + total * 1000
                                remaining = total * 1000; running = true
                                ClockData.setTimerEnd(context, endAt); AlarmScheduler.scheduleTimer(context, endAt)
                            }
                        }
                    },
                    onPause = {
                        if (running) {
                            remaining = max(0L, endAt - System.currentTimeMillis()); running = false
                            endAt = 0L; ClockData.clearTimerEnd(context); AlarmScheduler.cancelTimer(context)
                            val totalSeconds = remaining / 1000
                            hours = (totalSeconds / 3600).toString().padStart(2, '0')
                            minutes = ((totalSeconds % 3600) / 60).toString().padStart(2, '0')
                            seconds = (totalSeconds % 60).toString().padStart(2, '0')
                        }
                    },
                    onStop = {
                        running = false; endAt = 0L; remaining = 0L
                        ClockData.clearTimerEnd(context); AlarmScheduler.cancelTimer(context)
                        hours = "00"; minutes = "00"; seconds = "00"
                    },
                    onReset = {
                        running = false; endAt = 0L; remaining = 0L
                        ClockData.clearTimerEnd(context); AlarmScheduler.cancelTimer(context)
                        hours = "00"; minutes = "00"; seconds = "00"
                    }
                )
            }

            BottomTabs(selected = tab, onSelect = { tab = it })
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showNew) AlarmEditor(null, onDismiss = { showNew = false }, onSave = { alarm ->
        val updated = alarms + alarm
        alarms = updated; ClockData.saveAlarms(context, updated); onExactAlarmNeeded(); AlarmScheduler.scheduleAlarm(context, alarm)
        showNew = false
    })
    editing?.let { current ->
        AlarmEditor(current, onDismiss = { editing = null }, onSave = { updatedAlarm ->
            AlarmScheduler.cancelAlarm(context, current)
            val updated = alarms.map { if (it.id == current.id) updatedAlarm else it }
            alarms = updated; ClockData.saveAlarms(context, updated)
            if (updatedAlarm.enabled) { onExactAlarmNeeded(); AlarmScheduler.scheduleAlarm(context, updatedAlarm) }
            editing = null
        })
    }
}

@Composable
private fun AlarmCard(alarm: AlarmItem, onToggle: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(30.dp), color = if (alarm.enabled) Color(0xFF202027) else Color(0xFF393940), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { onEdit() }) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(String.format(Locale.getDefault(), "%02d:%02d", alarm.hour, alarm.minute), color = if (alarm.enabled) Color.White else Muted, fontSize = 43.sp, fontWeight = FontWeight.Medium)
                    }
                    val details = buildList {
                        if (alarm.label.isNotBlank()) add(alarm.label)
                        add(if (alarm.days.isEmpty()) "一度だけ" else weekNames.filterIndexed { index, _ -> (index + 1) in alarm.days }.joinToString(" "))
                    }.joinToString("  ·  ")
                    Text(details, color = if (alarm.enabled) Lime else Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Switch(checked = alarm.enabled, onCheckedChange = onToggle, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Lime, uncheckedTrackColor = Color(0xFF55555D)))
                Box {
                    Text("⋮", color = Muted, fontSize = 26.sp, modifier = Modifier.clickable { menu = true }.padding(start = 12.dp, end = 4.dp))
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("編集") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("削除") }, onClick = { menu = false; onDelete() })
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmEditor(initial: AlarmItem?, onDismiss: () -> Unit, onSave: (AlarmItem) -> Unit) {
    val context = LocalContext.current
    var soundUri by remember { mutableStateOf(initial?.soundUri) }
    var soundName by remember { mutableStateOf(initial?.soundName ?: "端末の既定音") }
    val soundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            keepAudioPermission(context, uri)
            soundUri = uri.toString()
            soundName = audioDisplayName(context, uri)
        }
    }
    var hour by remember { mutableIntStateOf(initial?.hour ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initial?.minute ?: 0) }
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var selectedDays by remember { mutableStateOf(initial?.days ?: emptySet()) }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF292932),
        title = { Text(if (initial == null) "アラームを追加" else "アラームを編集", color = Color.White) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(String.format(Locale.getDefault(), "%02d:%02d", hour, minute), color = Lime, fontSize = 42.sp,
                    modifier = Modifier.fillMaxWidth().clickable {
                        TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, false).show()
                    }, textAlign = TextAlign.Center)
                Text("タップして時刻を選ぶ", color = Muted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("ラベル（任意）") }, singleLine = true)
                Spacer(Modifier.height(10.dp))
                Text("アラーム音", color = Color.White)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(soundName, color = Lime, modifier = Modifier.weight(1f), maxLines = 1)
                    TextButton(onClick = { soundPicker.launch(arrayOf("audio/*")) }) { Text("ファイル選択", color = Lime) }
                }
                if (soundUri != null) {
                    TextButton(onClick = { soundUri = null; soundName = "端末の既定音" }) { Text("既定音に戻す", color = Muted) }
                }
                Spacer(Modifier.height(8.dp))
                Text("繰り返し", color = Color.White)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    weekNames.forEachIndexed { index, day ->
                        val dayNumber = index + 1
                        val selected = dayNumber in selectedDays
                        Box(Modifier.size(36.dp).clip(CircleShape).background(if (selected) Lime else Color(0xFF41414A)).clickable {
                            selectedDays = if (selected) selectedDays - dayNumber else selectedDays + dayNumber
                        }, contentAlignment = Alignment.Center) {
                            Text(day, color = if (selected) Color(0xFF161616) else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("有効", color = Color.White, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
            }
        },
        confirmButton = { TextButton(onClick = {
            onSave(AlarmItem(initial?.id ?: System.currentTimeMillis(), hour, minute, label.trim(), selectedDays, enabled, soundUri, soundName))
        }) { Text("保存", color = Lime) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("キャンセル", color = Muted) } }
    )
}

@Composable
private fun ColumnScope.TimerPanel(
    hours: String, minutes: String, seconds: String,
    onHours: (String) -> Unit, onMinutes: (String) -> Unit, onSeconds: (String) -> Unit,
    remaining: Long, running: Boolean,
    timerSoundName: String, onChooseSound: () -> Unit, onResetSound: () -> Unit,
    onPreset: (String, String, String) -> Unit,
    onStart: () -> Unit, onPause: () -> Unit, onStop: () -> Unit, onReset: () -> Unit
) {
    val totalMs = (hours.toLongOrNull() ?: 0) * 3_600_000L + (minutes.toLongOrNull() ?: 0) * 60_000L + (seconds.toLongOrNull() ?: 0) * 1000L
    val progress = if (running) (remaining.toFloat() / max(1L, totalMs).toFloat()).coerceIn(0f, 1f) else 0f
    Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(260.dp)) {
            CircularProgressIndicator(progress = if (running) progress else 1f, modifier = Modifier.fillMaxSize(), color = Lime, trackColor = Color(0xFF33333D), strokeWidth = 6.dp)
            if (running) {
                Text(formatDuration(remaining / 1000), color = Lime, fontSize = 44.sp, fontWeight = FontWeight.Medium)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeField(hours, "時間", onHours, enabled = !running)
                    Text(":", color = Lime, fontSize = 42.sp, modifier = Modifier.padding(top = 16.dp))
                    TimeField(minutes, "分", onMinutes, enabled = !running)
                    Text(":", color = Lime, fontSize = 42.sp, modifier = Modifier.padding(top = 16.dp))
                    TimeField(seconds, "秒", onSeconds, enabled = !running)
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Preset("00:01:40") { onPreset("00", "01", "40") }
            Preset("00:15:00") { onPreset("00", "15", "00") }
            Preset("01:10:00") { onPreset("01", "10", "00") }
        }
        Spacer(Modifier.height(18.dp))
        Surface(color = Color(0xFF28282E), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("タイマー音", color = Muted, fontSize = 12.sp)
                    Text(timerSoundName, color = Color.White, maxLines = 1, fontSize = 14.sp)
                }
                TextButton(onClick = onChooseSound) { Text("ファイル選択", color = Lime) }
                if (timerSoundName != "端末の既定音") TextButton(onClick = onResetSound) { Text("戻す", color = Muted) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            BigRoundButton(if (running) "一時停止" else "リセット", enabled = !running || remaining > 0L, onClick = { if (running) onPause() else onReset() })
            BigRoundButton(if (running) "停止" else "開始", enabled = running || totalMs > 0, onClick = { if (running) onStop() else onStart() })
        }
    }
}

@Composable
private fun TimeField(value: String, label: String, onValue: (String) -> Unit, enabled: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(72.dp)) {
        Text(label, color = Muted, fontSize = 14.sp)
        OutlinedTextField(value = value, onValueChange = { input ->
            onValue(input.filter(Char::isDigit).take(2).padStart(2, '0'))
        }, enabled = enabled, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = Lime, fontSize = 34.sp, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, disabledBorderColor = Color.Transparent, cursorColor = Lime))
    }
}

@Composable
private fun Preset(label: String, onClick: () -> Unit) {
    Surface(color = Color(0xFF414149), shape = RoundedCornerShape(30.dp), modifier = Modifier.clickable(onClick = onClick)) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp), fontSize = 14.sp)
    }
}

@Composable
private fun BigRoundButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(136.dp).clip(CircleShape).background(if (enabled) Lime else Color(0xFF343B27)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) Color(0xFF1A1A1A) else Muted, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BottomTabs(selected: Int, onSelect: (Int) -> Unit) {
    Surface(color = Color(0xFF28282E), shape = RoundedCornerShape(40.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.padding(7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("◷" to "アラーム", "⌛" to "タイマー").forEachIndexed { index, item ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(32.dp)).background(if (selected == index) Color(0xFF3B3B42) else Color.Transparent)
                    .clickable { onSelect(index) }.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(item.first, color = if (selected == index) Lime else Color.White, fontSize = 25.sp)
                    Text(item.second, color = if (selected == index) Lime else Muted, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d:%02d", h, m, s)
}
