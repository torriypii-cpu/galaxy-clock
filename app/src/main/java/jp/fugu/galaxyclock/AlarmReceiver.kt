package jp.fugu.galaxyclock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("alarm_id", 0L)
        val label = intent.getStringExtra("alarm_label") ?: "アラーム"
        val isTimer = intent.getBooleanExtra("is_timer", false)
        val soundUri = intent.getStringExtra("sound_uri")?.takeIf { it.isNotBlank() }

        if (isTimer) {
            ClockData.clearTimerEnd(context)
        } else {
            val alarm = ClockData.getAlarms(context).firstOrNull { it.id == id }
            if (alarm != null) {
                if (alarm.days.isEmpty()) {
                    ClockData.saveAlarms(context, ClockData.getAlarms(context).map {
                        if (it.id == id) it.copy(enabled = false) else it
                    })
                } else {
                    // 次回分を登録（同じ時刻の次の該当曜日）
                    AlarmScheduler.scheduleAlarm(context, alarm)
                }
            }
        }
        AlarmNotifications.showRinging(context, id, label, soundUri)
    }
}
