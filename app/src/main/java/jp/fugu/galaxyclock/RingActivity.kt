package jp.fugu.galaxyclock

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class RingActivity : ComponentActivity() {
    private var player: MediaPlayer? = null
    private var alarmId: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        alarmId = intent.getLongExtra("alarm_id", 0L)
        val label = intent.getStringExtra("alarm_label") ?: "アラーム"
        val uriString = intent.getStringExtra("sound_uri")
        startRinging(uriString)

        setContent {
            MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme(primary = Color(0xFFA8E64A))) {
                Column(
                    modifier = Modifier.fillMaxSize().background(Color(0xFF101020)).padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("時間やで", color = Color(0xFFA8E64A), fontSize = 20.sp)
                    Spacer(Modifier.height(16.dp))
                    Text(label, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(42.dp))
                    Button(
                        onClick = { stopRinging() },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA8E64A)),
                        modifier = Modifier.height(72.dp)
                    ) {
                        Text("止める", color = Color(0xFF171717), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    private fun startRinging(selected: String?) {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        fun buildPlayer(uri: Uri): MediaPlayer = MediaPlayer().apply {
            setAudioAttributes(audioAttributes)
            setDataSource(this@RingActivity, uri)
            isLooping = true
            prepare()
            start()
        }

        player = runCatching {
            if (!selected.isNullOrBlank()) buildPlayer(Uri.parse(selected))
            else throw IllegalStateException("既定のアラーム音を使う")
        }.getOrElse {
            val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            runCatching { defaultUri?.let(::buildPlayer) }.getOrNull()
        }
    }

    private fun stopRinging() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        AlarmNotifications.dismiss(this, alarmId)
        finish()
    }

    override fun onDestroy() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        super.onDestroy()
    }
}
