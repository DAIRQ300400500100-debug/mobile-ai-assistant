package com.mobileai.assistant

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.mobileai.assistant.ai.AssistantEngine
import com.mobileai.assistant.data.Prefs
import com.mobileai.assistant.tools.DeviceTools
import com.mobileai.assistant.voice.SpeechRecognizerManager
import com.mobileai.assistant.voice.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AssistantForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "assistant_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "action_start_listening"
        const val ACTION_STOP = "action_stop_listening"

        fun isEnabled(context: Context): Boolean {
            return Prefs(context).isServiceEnabled
        }

        fun startService(context: Context) {
            val intent = Intent(context, AssistantForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            context.stopService(Intent(context, AssistantForegroundService::class.java))
        }
    }

    private lateinit var prefs: Prefs
    private lateinit var tools: DeviceTools
    private lateinit var engine: AssistantEngine
    private lateinit var speaker: Speaker
    private lateinit var recognizer: SpeechRecognizerManager

    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val _listeningState = MutableStateFlow(ListeningState.IDLE)
    val listeningState: StateFlow<ListeningState> = _listeningState

    private var currentNotificationId = NOTIFICATION_ID

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(applicationContext)
        tools = DeviceTools(applicationContext)
        engine = AssistantEngine(prefs, tools)
        speaker = Speaker(applicationContext)
        recognizer = SpeechRecognizerManager(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startListening()
            ACTION_STOP -> stopListening()
            null -> {
                if (prefs.isServiceEnabled) {
                    startListening()
                } else {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        recognizer.release()
        speaker.shutdown()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            channel.description = getString(R.string.channel_description)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        val ar = prefs.language == "ar"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(if (ar) "المساعد الصوتي" else "Voice Assistant")
            .setContentText(if (ar) "جاهز للاستماع" else "Listening for voice commands")
            .setSmallIcon(R.drawable.ic_microphone)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    fun startListening() {
        if (_listeningState.value == ListeningState.LISTENING) {
            stopListening()
            return
        }
        speaker.stop()
        _listeningState.value = ListeningState.LISTENING
        startForeground(NOTIFICATION_ID, createNotification())

        serviceScope.launch {
            val lang = prefs.language
            recognizer.start(lang, object : SpeechRecognizerManager.Callback {
                override fun onReady() {}
                override fun onPartial(text: String) {
                    // Update notification with partial text if needed
                }
                override fun onFinal(text: String) {
                    _listeningState.value = ListeningState.THINKING
                    val trimmed = text.trim()
                    if (trimmed.isNotEmpty()) {
                        serviceScope.launch { processCommand(trimmed) }
                    } else {
                        stopListening()
                    }
                }
                override fun onError(message: String) {
                    _listeningState.value = ListeningState.IDLE
                    stopSelf()
                }
                override fun onEnd() {
                    if (_listeningState.value == ListeningState.LISTENING) {
                        _listeningState.value = ListeningState.IDLE
                    }
                }
            })
        }
    }

    fun stopListening() {
        recognizer.stop()
        _listeningState.value = ListeningState.IDLE
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun processCommand(text: String) {
        val outcome = withContext(Dispatchers.Default) { engine.handle(text) }
        if (prefs.voiceOutput) {
            speaker.speak(outcome.reply)
            speaker.awaitDone(timeoutMs = 15_000)
        }
        _listeningState.value = ListeningState.IDLE
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}