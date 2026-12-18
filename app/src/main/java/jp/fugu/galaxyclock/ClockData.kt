package jp.fugu.galaxyclock

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

data class AlarmItem(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val days: Set<Int> = emptySet(), // Calendar.SUNDAY = 1 ... SATURDAY = 7
    val enabled: Boolean = true,
    val soundUri: String? = null,
    val soundName: String = "端末の既定音"
)

object ClockData {
    private const val PREFS = "galaxy_clock"
    private const val ALARMS = "alarms_json"
    const val TIMER_END = "timer_end"
    const val TIMER_SOUND_URI = "timer_sound_uri"
    const val TIMER_SOUND_NAME = "timer_sound_name"
    const val TIMER_ID = 94001

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getAlarms(context: Context): List<AlarmItem> {
        val raw = prefs(context).getString(ALARMS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val daysArray = o.optJSONArray("days") ?: JSONArray()
                AlarmItem(
                    id = o.getLong("id"), hour = o.getInt("hour"), minute = o.getInt("minute"),
                    label = o.optString("label", ""),
                    days = (0 until daysArray.length()).map { daysArray.getInt(it) }.toSet(),
                    enabled = o.optBoolean("enabled", true),
                    soundUri = o.optString("soundUri", "").takeIf { it.isNotBlank() },
                    soundName = o.optString("soundName", "端末の既定音")
                )
            }
        } catch (_: Exception) { emptyList() }
    }

    fun saveAlarms(context: Context, alarms: List<AlarmItem>) {
        val array = JSONArray()
        alarms.forEach { alarm ->
            val days = JSONArray().apply { alarm.days.sorted().forEach { put(it) } }
            array.put(
                JSONObject().put("id", alarm.id).put("hour", alarm.hour)
                    .put("minute", alarm.minute).put("label", alarm.label)
                    .put("days", days).put("enabled", alarm.enabled)
                    .put("soundUri", alarm.soundUri ?: "").put("soundName", alarm.soundName)
            )
        }
        prefs(context).edit().putString(ALARMS, array.toString()).apply()
    }

    fun timerEnd(context: Context): Long = prefs(context).getLong(TIMER_END, 0L)
    fun setTimerEnd(context: Context, millis: Long) = prefs(context).edit().putLong(TIMER_END, millis).apply()
    fun clearTimerEnd(context: Context) = prefs(context).edit().remove(TIMER_END).apply()

    fun timerSoundUri(context: Context): String? = prefs(context).getString(TIMER_SOUND_URI, "")?.takeIf { it.isNotBlank() }
    fun timerSoundName(context: Context): String = prefs(context).getString(TIMER_SOUND_NAME, "端末の既定音") ?: "端末の既定音"
    fun setTimerSound(context: Context, uri: String?, name: String) =
        prefs(context).edit().putString(TIMER_SOUND_URI, uri ?: "").putString(TIMER_SOUND_NAME, name).apply()
}

object AlarmScheduler {
    fun exactAllowed(context: Context): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem) {
        if (!alarm.enabled || !exactAllowed(context)) return
        val whenAt = nextAlarmMillis(alarm)
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "jp.fugu.galaxyclock.ALARM_${alarm.id}"
            putExtra("alarm_id", alarm.id)
            putExtra("alarm_label", alarm.label.ifBlank { "アラーム" })
            putExtra("is_timer", false)
            putExtra("sound_uri", alarm.soundUri ?: "")
            putExtra("sound_name", alarm.soundName)
        }
        val pi = PendingIntent.getBroadcast(context, alarm.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val info = AlarmManager.AlarmClockInfo(whenAt, pi)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAlarmClock(info, pi)
    }

    fun cancelAlarm(context: Context, alarm: AlarmItem) {
        val intent = Intent(context, AlarmReceiver::class.java).apply { action = "jp.fugu.galaxyclock.ALARM_${alarm.id}" }
        val pi = PendingIntent.getBroadcast(context, alarm.id.toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi)
        pi.cancel()
    }

    fun scheduleTimer(context: Context, endMillis: Long) {
        if (!exactAllowed(context)) return
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "jp.fugu.galaxyclock.TIMER"
            putExtra("alarm_id", ClockData.TIMER_ID.toLong())
            putExtra("alarm_label", "タイマー")
            putExtra("is_timer", true)
            putExtra("sound_uri", ClockData.timerSoundUri(context) ?: "")
            putExtra("sound_name", ClockData.timerSoundName(context))
        }
        val pi = PendingIntent.getBroadcast(context, ClockData.TIMER_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val info = AlarmManager.AlarmClockInfo(endMillis, pi)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAlarmClock(info, pi)
    }

    fun cancelTimer(context: Context) {
        val intent = Intent(context, AlarmReceiver::class.java).apply { action = "jp.fugu.galaxyclock.TIMER" }
        val pi = PendingIntent.getBroadcast(context, ClockData.TIMER_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi)
        pi.cancel()
        ClockData.clearTimerEnd(context)
    }

    fun rescheduleAll(context: Context) {
        if (!exactAllowed(context)) return
        ClockData.getAlarms(context).filter { it.enabled }.forEach { scheduleAlarm(context, it) }
        val end = ClockData.timerEnd(context)
        if (end > System.currentTimeMillis()) scheduleTimer(context, end)
        else if (end != 0L) ClockData.clearTimerEnd(context)
    }

    private fun nextAlarmMillis(alarm: AlarmItem): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarm.hour); set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (alarm.days.isEmpty()) {
            if (!target.after(now)) target.add(Calendar.DAY_OF_YEAR, 1)
            return target.timeInMillis
        }
        for (offset in 0..7) {
            val candidate = (target.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            if (candidate.after(now) && candidate.get(Calendar.DAY_OF_WEEK) in alarm.days) return candidate.timeInMillis
        }
        return (target.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }.timeInMillis
    }
}
