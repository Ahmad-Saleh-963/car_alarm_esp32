package com.ahmad.esp32alarm.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import com.ahmad.esp32alarm.MainActivity
import com.ahmad.esp32alarm.R
import com.ahmad.esp32alarm.storage.SecurePreferences
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.min
import androidx.core.net.toUri

class AlarmSocketService : Service() {

    companion object {
        const val ACTION_START = "alarm.START"
        const val ACTION_STOP = "alarm.STOP"
        const val ACTION_COMMAND = "alarm.COMMAND"

        const val EXTRA_HOST = "host"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_COMMAND = "command"

        const val CHANNEL_SERVICE = "alarm_service"
        const val CHANNEL_ALERT = "alarm_alert"
        const val CHANNEL_SIREN_V2 = "alarm_siren_v2"

        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_STATUS_ID = 1002
        const val TAG = "ESP32Alarm"
        const val ACTION_STATUS_UPDATE = "com.ahmad.esp32alarm.STATUS_UPDATE"
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var securePreferences: SecurePreferences

    private var client: OkHttpClient? = null
    private var socket: WebSocket? = null
    private var alarmMediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    @Volatile
    private var running = false

    @Volatile
    private var authenticated = false

    private var host = ""
    private var token = ""

    private var reconnectDelay = 1000L
    private val maxReconnectDelay = 10000L

    private var reconnectTask: Runnable? = null
    private var heartbeatTask: Runnable? = null
    private var connectionGeneration = 0
    private var lastAuthTime = 0L
    private var motionNotificationId: Int? = null

    override fun onCreate() {
        super.onCreate()
        securePreferences = SecurePreferences(this)
        createNotificationChannels()

        client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(3, TimeUnit.SECONDS)
            .pingInterval(2, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                return START_NOT_STICKY
            }

            ACTION_COMMAND -> {
                val command = intent.getStringExtra(EXTRA_COMMAND)
                if (command != null) {
                    if (command == "SILENCE" || command == "BUZZER_OFF") {
                        stopSirenSound()
                    }
                    sendCommand(command)
                }
                return START_STICKY
            }
        }

        val suppliedHost = intent?.getStringExtra(EXTRA_HOST)
        val suppliedToken = intent?.getStringExtra(EXTRA_TOKEN)

        if (!suppliedHost.isNullOrBlank() && !suppliedToken.isNullOrBlank()) {
            host = suppliedHost.trim()
            token = suppliedToken
            securePreferences.save(host, token)
        } else {
            val saved = securePreferences.load()
            if (saved == null) {
                saveMonitoringState(false, connected = false, auth = false)
                stopSelf()
                return START_NOT_STICKY
            }
            host = saved.first
            token = saved.second
        }

        if (!isValidHost(host) || token.isBlank()) {
            saveMonitoringState(false, connected = false, auth = false)
            stopSelf()
            return START_NOT_STICKY
        }

        if (running) return START_STICKY

        running = true
        saveMonitoringState(true, connected = false, auth = false)

        startForegroundNotification()
        connect()

        return START_STICKY
    }

    private fun isValidHost(value: String): Boolean {
        return value.matches(Regex("""^[a-zA-Z0-9.-]+$"""))
    }

    private fun saveMonitoringState(active: Boolean, connected: Boolean, auth: Boolean) {
        getSharedPreferences("service_state", MODE_PRIVATE)
            .edit {
                putBoolean("is_monitoring", active)
                putBoolean("is_connected", connected)
                putBoolean("is_authenticated", auth)
            }
    }

    // ---------------- FOREGROUND ----------------

    private fun startForegroundNotification() {
        val notification = buildServiceNotification("جاري الاتصال بجهاز ESP32...")
        val type = if (Build.VERSION.SDK_INT >= 29) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            type
        )
    }

    private fun buildServiceNotification(message: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("نظام الحماية الذكي")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun updateServiceStatus(message: String, connected: Boolean, auth: Boolean) {
        getSharedPreferences("service_state", MODE_PRIVATE)
            .edit {
                putString("status", message)
                putBoolean("is_connected", connected)
                putBoolean("is_authenticated", auth)
            }

        val broadcastIntent = Intent(ACTION_STATUS_UPDATE).apply {
            putExtra("status", message)
            putExtra("is_connected", connected)
            putExtra("is_authenticated", auth)
            setPackage(packageName)
        }
        sendBroadcast(broadcastIntent)

        try {
            NotificationManagerCompat.from(this).notify(
                NOTIFICATION_ID,
                buildServiceNotification(message)
            )
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission missing for status update", e)
        }
    }

    private fun showStatusNotification(title: String, message: String) {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return

        val notification = NotificationCompat.Builder(this, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        try {
            manager.notify(NOTIFICATION_STATUS_ID, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Connection notification error", e)
        }
    }

    // ---------------- NOTIFICATION CHANNELS ----------------

    private fun createNotificationChannels() {

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "مراقبة ESP32",
            NotificationManager.IMPORTANCE_LOW
        )

        val alertChannel = NotificationChannel(
            CHANNEL_ALERT,
            "تنبيهات الحالة والاتصال",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات حالة الاتصال والمصادقة"
            enableVibration(true)
        }

        val sirenChannel = NotificationChannel(
            CHANNEL_SIREN_V2,
            "إنذار السرقة الخطير (الزمور)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إنذار أمني خطير عند كشف حركة أو سرقة"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 1000, 300, 1000, 300, 1000)
            setSound(null, null)
        }

        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(serviceChannel)
        manager.createNotificationChannel(alertChannel)
        manager.createNotificationChannel(sirenChannel)
    }

    // ---------------- CONNECTION ----------------

    @Synchronized
    private fun connect() {
        if (!running || socket != null) return

        val generation = ++connectionGeneration
        val request = Request.Builder()
            .url("ws://$host:81")
            .build()

        updateServiceStatus("جاري الاتصال بـ ESP32 ($host)...", connected = true, auth = false)

        val newSocket = client?.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (!isCurrent(webSocket, generation)) {
                        webSocket.cancel()
                        return
                    }
                    Log.i(TAG, "WebSocket connected")
                    webSocket.send("AUTH $token")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (!isCurrent(webSocket, generation)) return
                    handleMessage(webSocket, text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    clearSocket(webSocket, generation)
                    updateServiceStatus("انقطع الاتصال مع ESP32", connected = false, auth = false)
                    showStatusNotification("انقطع الاتصال", "فقد الاتصال مع جهاز ESP32")
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    clearSocket(webSocket, generation)
                    Log.e(TAG, "WebSocket failure", t)
                    updateServiceStatus("فشل الاتصال بـ ESP32", connected = false, auth = false)
                    showStatusNotification("خطأ في الاتصال", "تعذر الاتصال بـ ESP32 على العنوان $host")
                    scheduleReconnect()
                }
            }
        )

        socket = newSocket
    }

    @Synchronized
    private fun isCurrent(webSocket: WebSocket, generation: Int): Boolean {
        return running && socket === webSocket && connectionGeneration == generation
    }

    @Synchronized
    private fun clearSocket(webSocket: WebSocket, generation: Int) {
        if (socket === webSocket && generation == connectionGeneration) {
            socket = null
            authenticated = false
        }
    }

    // ---------------- MESSAGE HANDLING ----------------

    private fun handleMessage(webSocket: WebSocket, text: String) {
        if (text == "PONG") return

        try {
            val json = JSONObject(text)

            when (json.optString("event")) {
                "connected" -> {
                    Log.i(TAG, "Authenticating...")
                }

                "authenticated", "auth_ok" -> {
                    authenticated = true
                    reconnectDelay = 1000L
                    lastAuthTime = System.currentTimeMillis()

                    updateServiceStatus("متصل بنجاح - نظام الحماية نشط", connected = true, auth = true)
                    showStatusNotification("اتصال ناجح", "تم الاتصال بنجاح بـ ESP32 والمصادقة بنجاح ✅")

                    startHeartbeat()
                    webSocket.send("STATUS")
                }

                "auth_failed" -> {
                    authenticated = false
                    updateServiceStatus("فشل التحقق من كلمة المرور", connected = true, auth = false)
                    showStatusNotification("فشل المصادقة", "كلمة مرور ESP32 غير صحيحة ❌")
                    stopMonitoring()
                }

                "motion_detected" -> {
                    if (!authenticated) return
                    handleMotion(webSocket, json)
                }

                "motion_ended" -> {
                    updateServiceStatus("متصل - لا توجد حركة حالياً", connected = true, auth = true)
                }

                "heartbeat", "status" -> {
                    updateServiceStatus("متصل - المراقبة نشطة", connected = true, auth = true)
                }

                "armed" -> {
                    updateServiceStatus("نظام الحماية مفعل (ARMED)", connected = true, auth = true)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit().putBoolean("is_armed", true).apply()
                }

                "disarmed" -> {
                    updateServiceStatus("نظام الحماية معطل (DISARMED)", connected = true, auth = true)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit().putBoolean("is_armed", false).apply()
                    stopSirenSound()
                }

                "buzzer_on" -> {
                    updateServiceStatus("الزمور اليدوي يعمل 🔊", connected = true, auth = true)
                }

                "buzzer_off" -> {
                    updateServiceStatus("تم إيقاف الزمور اليدوي 🔇", connected = true, auth = true)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Message parsing error", e)
        }
    }

    // ---------------- MOTION + ACK + ALARM ACTIVE CHECK ----------------

    private fun handleMotion(webSocket: WebSocket, json: JSONObject) {
        val sequence = json.optLong("sequence", -1L)
        val bootId = json.optString("boot_id", "")

        if (sequence < 0 || bootId.isBlank()) return

        val eventId = "$bootId:$sequence"
        val prefs = getSharedPreferences("alarm_events", MODE_PRIVATE)
        val lastEvent = prefs.getString("last_event_id", "")
        val lastTriggerTime = prefs.getLong("last_trigger_time", 0L)

        val currentTime = System.currentTimeMillis()

        if (currentTime - lastAuthTime < 3000) {
            webSocket.send("ACK:$sequence")
            Log.i(TAG, "Ignored historical motion event during initial connection grace period: $eventId")
            return
        }

        // 5-SECOND DEBOUNCE COOLDOWN WINDOW: Ignore multiple rapid consecutive triggers
        if (currentTime - lastTriggerTime < 5000L) {
            webSocket.send("ACK:$sequence")
            Log.i(TAG, "Ignored motion event within 5s debounce cooldown window: $eventId")
            return
        }

        val isAlarmActive = (alarmMediaPlayer != null && alarmMediaPlayer?.isPlaying == true) ||
                getSharedPreferences("service_state", MODE_PRIVATE).getBoolean("motion_alert_active", false)

        if (isAlarmActive) {
            webSocket.send("ACK:$sequence")
            Log.i(TAG, "Alarm is already ringing/active. Ignoring subsequent motion event: $eventId")
            return
        }

        if (lastEvent != eventId) {
            prefs.edit {
                putString("last_event_id", eventId)
                putLong("last_trigger_time", currentTime)
            }

            getSharedPreferences("service_state", MODE_PRIVATE)
                .edit {
                    putBoolean("motion_alert_active", true)
                }

            updateServiceStatus("🚨 تحذير: تم رصد حركة واقتحام!", connected = true, auth = true)

            playSirenSound()
            showMotionNotification(eventId)

            // Auto-launch Emergency Full-Screen Activity
            try {
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra("is_motion_alert", true)
                }
                startActivity(launchIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch main activity directly", e)
            }
        }

        webSocket.send("ACK:$sequence")
    }

    private fun playSirenSound() {
        try {
            stopSirenSound()

            // Heavy Phone Vibration
            startHeavyVibration()

            // FORCE MAXIMUM ALARM VOLUME
            val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)

            val settingsPrefs = getSharedPreferences("alarm_settings", MODE_PRIVATE)
            val soundType = settingsPrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT"
            val customUriStr = settingsPrefs.getString("alarm_custom_uri", null)

            var soundUri: Uri

            if (soundType == "CUSTOM" && !customUriStr.isNullOrBlank()) {
                soundUri = try {
                    val parsedUri = customUriStr.toUri()
                    contentResolver.openInputStream(parsedUri)?.close()
                    parsedUri
                } catch (e: Exception) {
                    Log.w(TAG, "Custom audio file missing. Falling back to default alarm.", e)
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
            } else if (soundType == "POLICE") {
                soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            } else {
                soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }

            alarmMediaPlayer = MediaPlayer().apply {
                setDataSource(applicationContext, soundUri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
            Log.i(TAG, "Alarm siren started playing exclusively with sound type: $soundType.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play siren sound, using absolute fail-safe fallback", e)
            try {
                val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                alarmMediaPlayer = MediaPlayer.create(applicationContext, fallbackUri).apply {
                    isLooping = true
                    start()
                }
            } catch (ex: Exception) {
                Log.e(TAG, "Absolute fallback failed", ex)
            }
        }
    }

    private fun startHeavyVibration() {
        try {
            val pattern = longArrayOf(0, 1000, 200, 1000, 200, 1000)
            if (Build.VERSION.SDK_INT >= 31) {
                val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibrator = vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                vibrator = getSystemService(VIBRATOR_SERVICE) as Vibrator
            }

            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start vibration", e)
        }
    }

    private fun stopHeavyVibration() {
        try {
            vibrator?.cancel()
            vibrator = null
        } catch (_: Exception) {}
    }

    private fun stopSirenSound() {
        try {
            stopHeavyVibration()

            alarmMediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            alarmMediaPlayer = null

            motionNotificationId?.let { notificationId ->
                NotificationManagerCompat.from(this).cancel(notificationId)
            }
            motionNotificationId = null

            getSharedPreferences("service_state", MODE_PRIVATE)
                .edit()
                .putBoolean("motion_alert_active", false)
                .apply()

            Log.i(TAG, "Alarm siren stopped.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop siren sound", e)
        }
    }

    // ---------------- MOTION NOTIFICATION (FULL SCREEN INTENT) ----------------

    @SuppressLint("FullScreenIntentPolicy")
    private fun showMotionNotification(eventId: String): Boolean {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return false

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val alertIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("is_motion_alert", true)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            300,
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silenceIntent = Intent(this, AlarmSocketService::class.java).apply {
            action = ACTION_COMMAND
            putExtra(EXTRA_COMMAND, "SILENCE")
        }
        val silencePendingIntent = PendingIntent.getService(
            this,
            200,
            silenceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_SIREN_V2)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🚨 تحذير أمني خطير - سرقة/حركة!")
            .setContentText("تم رصد حركة في المكان! اضغط لفتح التطبيق.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("تم اكتشاف حركة بواسطة حساس ESP32. يرجى التحقق فوراً من المكان أو إسكات الإنذار.")
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setSound(null)
            .setDefaults(0)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(R.drawable.ic_launcher_foreground, "إسكات الإنذار", silencePendingIntent)
            .build()

        val id = 2000 + (eventId.hashCode() and 0x7FFFFFFF) % 100000
        motionNotificationId?.let { previousId ->
            NotificationManagerCompat.from(this).cancel(previousId)
        }
        motionNotificationId = id

        return try {
            manager.notify(id, notification)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification permission denied", e)
            false
        }
    }

    // ---------------- HEARTBEAT ----------------

    private fun startHeartbeat() {
        heartbeatTask?.let { handler.removeCallbacks(it) }

        val task = object : Runnable {
            override fun run() {
                if (!running || !authenticated) return
                socket?.send("PING")
                handler.postDelayed(this, 5000)
            }
        }

        heartbeatTask = task
        handler.post(task)
    }

    // ---------------- COMMANDS ----------------

    private fun sendCommand(command: String) {
        if (!running || !authenticated) {
            if (command == "SILENCE" || command == "BUZZER_OFF") {
                stopSirenSound()
            }
            return
        }

        val allowed = setOf(
            "ARM",
            "DISARM",
            "SILENCE",
            "STATUS",
            "BUZZER_ON",
            "BUZZER_OFF",
            "AUTO_BUZZER_ON",
            "AUTO_BUZZER_OFF"
        )
        if (command !in allowed) return

        if (command == "SILENCE" || command == "BUZZER_OFF") {
            stopSirenSound()
        }

        socket?.send(command)
    }

    // ---------------- RECONNECT ----------------

    @Synchronized
    private fun scheduleReconnect() {
        if (!running || reconnectTask != null) return

        authenticated = false
        heartbeatTask?.let { handler.removeCallbacks(it) }

        updateServiceStatus("انقطع الاتصال - جاري التوصيل التلقائي...", connected = false, auth = false)

        val delay = reconnectDelay
        reconnectDelay = min(reconnectDelay * 2, maxReconnectDelay)

        val task = Runnable {
            reconnectTask = null
            if (running && socket == null) {
                connect()
            }
        }

        reconnectTask = task
        handler.postDelayed(task, delay)
    }

    // ---------------- STOP ----------------

    @Synchronized
    private fun stopMonitoring() {
        running = false
        authenticated = false
        saveMonitoringState(false, connected = false, auth = false)
        stopSirenSound()

        reconnectTask?.let { handler.removeCallbacks(it) }
        heartbeatTask?.let { handler.removeCallbacks(it) }

        reconnectTask = null
        heartbeatTask = null
        connectionGeneration++

        socket?.close(1000, "Stopped")
        socket = null

        client?.dispatcher?.cancelAll()
        updateServiceStatus("المراقبة متوقفة", connected = false, auth = false)

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        authenticated = false
        stopSirenSound()

        handler.post {
            handler.removeCallbacksAndMessages(null)
        }
        socket?.cancel()
        socket = null

        client?.dispatcher?.cancelAll()
        client?.connectionPool?.evictAll()
        client?.dispatcher?.executorService?.shutdown()

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
