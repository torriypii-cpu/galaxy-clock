package jp.fugu.galaxyclock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object AlarmNotifications {
    const val CHANNEL_ID = "clock_ringing"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "アラームとタイマー",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "設定したアラームとタイマーのお知らせ"
                setSound(null, null) // 音声ファイルの再生は RingActivity 側で行う
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    fun showRinging(context: Context, id: Long, label: String, soundUri: String?) {
        createChannel(context)
        val openIntent = Intent(context, RingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("alarm_id", id)
            putExtra("alarm_label", label)
            putExtra("sound_uri", soundUri ?: "")
        }
        val activityPending = PendingIntent.getActivity(
            context, id.toInt(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(label)
            .setContentText("時間になったで。タップして止めてな")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(activityPending, true)
            .setContentIntent(activityPending)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id.toInt(), notification) }
    }

    fun dismiss(context: Context, id: Long) {
        NotificationManagerCompat.from(context).cancel(id.toInt())
    }
}
