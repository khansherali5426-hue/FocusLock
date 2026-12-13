package com.focuslock.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.focuslock.app.R
import com.focuslock.app.admin.FocusLockAdmin
import com.focuslock.app.lockdown.SessionManager
import com.focuslock.app.lockdown.Store
import com.focuslock.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Admin voice rescue (temporary, opt-in from Settings → Options).
 *
 * While running, it listens (on-device where available) for the admin
 * phrase "I am admin Sher Ali". Hearing it releases any running session,
 * brings Focus's icon back, removes the device admin and opens the system
 * uninstall dialog — the device owner's guaranteed way out of any stuck
 * state on their own device. Never runs unless the owner enables it.
 */
class RescueVoiceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var stopped = false

    override fun onBind(intent: Intent?): android.os.IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createChannel()
        startForeground(NOTIF_ID, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!stopped) startListening()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopped = true
        isRunning = false
        try {
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
        scope.cancel()
        super.onDestroy()
    }

    private fun startListening() {
        if (listening || stopped) return
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                stopSelf()
                return
            }
            val engine = if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            } else {
                SpeechRecognizer.createSpeechRecognizer(this)
            }
            recognizer = engine
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onResults(results: Bundle?) {
                    listening = false
                    val texts = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )
                    if (texts.orEmpty().any { isAdminPhrase(it) }) rescue()
                    scheduleRestart()
                }

                override fun onError(error: Int) {
                    listening = false
                    scheduleRestart()
                }

                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            engine.startListening(intent)
            listening = true
        } catch (_: Exception) {
            listening = false
            scheduleRestart()
        }
    }

    private fun scheduleRestart() {
        if (stopped) return
        scope.launch {
            delay(600)
            try {
                recognizer?.destroy()
            } catch (_: Exception) {
            }
            recognizer = null
            startListening()
        }
    }

    private fun isAdminPhrase(text: String): Boolean {
        val normalized = text.lowercase().replace(Regex("[^a-z]+"), " ").trim()
        return normalized.contains("sher ali") ||
            (normalized.contains("sher") && normalized.contains("ali"))
    }

    private fun rescue() {
        try {
            if (Store.session.value != null) {
                SessionManager.release(applicationContext, "voice-rescue")
            }
            SessionManager.showOwnLauncherIcon(applicationContext)
            val dpm = getSystemService(DEVICE_POLICY_SERVICE)
                as android.app.admin.DevicePolicyManager
            val admin = android.content.ComponentName(
                this, FocusLockAdmin::class.java
            )
            if (dpm.isAdminActive(admin)) dpm.removeActiveAdmin(admin)
        } catch (t: Throwable) {
            com.focuslock.app.FocusLockApp.logError("voice-rescue", t)
        }
        stopSelf()
        runCatching {
            startActivity(
                Intent(
                    Intent.ACTION_DELETE,
                    android.net.Uri.parse("package:$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                getString(R.string.notification_channel_session),
                NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) }
        )
    }

    private fun buildNotification(): Notification {
        val content = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_focus)
            .setContentTitle(getString(R.string.rescue_notif))
            .setContentText("“I am admin Sher Ali”")
            .setContentIntent(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        private const val CHANNEL = "admin_rescue"
        private const val NOTIF_ID = 77

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, RescueVoiceService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RescueVoiceService::class.java))
        }
    }
}
