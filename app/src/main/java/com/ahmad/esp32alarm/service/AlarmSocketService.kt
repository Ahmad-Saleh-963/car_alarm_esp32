package com.ahmad.esp32alarm.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.ahmad.esp32alarm.MainActivity
import com.ahmad.esp32alarm.R
import com.ahmad.esp32alarm.model.BuzzerTune
import com.ahmad.esp32alarm.receivers.BootReceiver
import com.ahmad.esp32alarm.storage.SecurePreferences
import com.ahmad.esp32alarm.utils.Esp32Discovery
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.min

class AlarmSocketService : Service() {

    companion object {
        const val ACTION_START = "alarm.START"
        const val ACTION_ENSURE_CONNECTION = "alarm.ENSURE_CONNECTION"
        const val ACTION_STOP = "alarm.STOP"
        const val ACTION_COMMAND = "alarm.COMMAND"
        const val ACTION_WATCHDOG = "com.ahmad.esp32alarm.WATCHDOG"
        const val ACTION_RESTART_SERVICE = "com.ahmad.esp32alarm.RESTART_SERVICE"

        const val EXTRA_HOST = "host"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_COMMAND = "command"

        const val CHANNEL_SERVICE = "alarm_service_v3"
        const val CHANNEL_ALERT = "alarm_alert"
        const val CHANNEL_SIREN_V2 = "alarm_siren_v2"

        const val NOTIFICATION_ID = 1001
        const val NOTIFICATION_STATUS_ID = 1002
        const val TAG = "ESP32Alarm"
        const val ACTION_STATUS_UPDATE = "com.ahmad.esp32alarm.STATUS_UPDATE"

        private fun cancelAlarm(context: Context, requestCode: Int, action: String) {
            val alarmManager = context.getSystemService(ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, BootReceiver::class.java).apply { this.action = action }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }

        fun scheduleWatchdog(context: Context) {
            try {
                val alarmManager = context.getSystemService(ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(context, BootReceiver::class.java).apply {
                    action = ACTION_WATCHDOG
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    1003,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val triggerAtMs = System.currentTimeMillis() + (3 * 60 * 1000L) // 3 minutes watchdog interval
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                Log.d(TAG, "Watchdog alarm scheduled successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Error scheduling watchdog alarm", e)
            }
        }

        fun cancelWatchdog(context: Context) {
            cancelAlarm(context, 1003, ACTION_WATCHDOG)
            cancelAlarm(context, 1004, ACTION_RESTART_SERVICE)
        }

        fun scheduleImmediateRestart(context: Context) {
            try {
                val alarmManager = context.getSystemService(ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(context, BootReceiver::class.java).apply {
                    action = ACTION_RESTART_SERVICE
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    1004,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val triggerAtMs = System.currentTimeMillis() + 1500L // 1.5 seconds later
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                Log.i(TAG, "Immediate restart alarm scheduled successfully")
            } catch (e: Exception) {
                Log.e(TAG, "Error scheduling immediate restart alarm", e)
            }
        }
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
    private val maxReconnectDelay = 30000L

    private var reconnectTask: Runnable? = null
    private var heartbeatTask: Runnable? = null
    private var authenticationTimeoutTask: Runnable? = null
    private val pendingCommands = ConcurrentLinkedQueue<String>()
    private var connectionGeneration = 0
    private var lastAuthTime = 0L
    private var lastPongTime = 0L
    private var motionNotificationId: Int? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val powerManager = getSystemService(POWER_SERVICE) as? PowerManager
                wakeLock = powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "ESP32Alarm:SocketWakeLock"
                )
            }
            wakeLock?.let {
                if (it.isHeld) it.release()
                it.acquire(10 * 60 * 1000L)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to acquire WakeLock", e)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let {
                if (it.isHeld) {
                    it.release()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to release WakeLock", e)
        }
        wakeLock = null
    }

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

        val connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                handler.post {
                    if (running && socket == null) {
                        reconnectTask?.let { handler.removeCallbacks(it) }
                        reconnectTask = null
                        reconnectDelay = 1000L
                        connect()
                    }
                }
            }

            override fun onLost(network: Network) {
                handler.post {
                    if (running) reconnectNow()
                }
            }
        }
        connectivityManager.registerDefaultNetworkCallback(callback)
        networkCallback = callback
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
                if (command != null) sendCommand(command)
                return START_STICKY
            }
        }

        val ensureConnection = intent?.action == ACTION_ENSURE_CONNECTION
        var targetChanged = false
        val suppliedHost = intent?.getStringExtra(EXTRA_HOST)
        val suppliedToken = intent?.getStringExtra(EXTRA_TOKEN)

        if (!suppliedHost.isNullOrBlank() && !suppliedToken.isNullOrBlank()) {
            val newHost = suppliedHost.trim()
            targetChanged = host != newHost || token != suppliedToken
            host = newHost
            token = suppliedToken
            if (targetChanged) {
                try {
                    securePreferences.save(host, token)
                } catch (e: IllegalStateException) {
                    Log.e(TAG, "Unable to persist the active ESP32 credentials", e)
                }
            }
        } else {
            val saved = securePreferences.load()
            if (saved == null) {
                Log.e(TAG, "Cannot start monitoring because no saved ESP32 credentials are available")
                stopMonitoring()
                return START_NOT_STICKY
            }
            targetChanged = host != saved.first || token != saved.second
            host = saved.first
            token = saved.second
        }

        if (!isValidHost(host) || token.isBlank()) {
            Log.e(TAG, "Cannot start monitoring with an invalid ESP32 host or empty token")
            stopMonitoring()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        scheduleWatchdog(this)

        startForegroundNotification()

        if (running) {
            when {
                targetChanged -> {
                    pendingCommands.clear()
                    reconnectNow()
                }
                ensureConnection && (
                    socket == null ||
                        authenticated && System.currentTimeMillis() - lastPongTime > 15000L
                    ) ->
                    reconnectNow()
                socket == null && reconnectTask == null -> connect()
            }
            return START_STICKY
        }

        running = true
        saveMonitoringState(true, connected = false, auth = false)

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
        val notification = buildServiceNotification("المراقبة تعمل في الخلفية، حتى عند إغلاق التطبيق")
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
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("🛡️ نظام الحماية الذكي")
            .setContentText(message)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }

        return builder.build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        Log.w(TAG, "onTaskRemoved: App swiped from recent apps list.")
        val prefs = getSharedPreferences("service_state", MODE_PRIVATE)
        val isMonitoringActive = prefs.getBoolean("is_monitoring", false)

        if (isMonitoringActive) {
            Log.i(TAG, "Monitoring is ACTIVE. Scheduling immediate watchdog restart intent.")
            scheduleImmediateRestart(this)

            val restartIntent = Intent(applicationContext, AlarmSocketService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(applicationContext, restartIntent)
            } catch (e: Exception) {
                Log.e(TAG, "Direct startForegroundService failed in onTaskRemoved", e)
            }
        }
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
            "خدمة المراقبة المستمرة (نظام الحماية)",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إشعار هادئ ودائم لحالة مراقبة جهاز ESP32 في الخلفية"
            setShowBadge(false)
        }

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

        if (client == null || client?.dispatcher?.executorService?.isShutdown == true) {
            client = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(3, TimeUnit.SECONDS)
                .pingInterval(2, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        val generation = ++connectionGeneration
        val request = Request.Builder()
            .url("ws://$host:81")
            .build()

        updateServiceStatus("جاري الاتصال بـ ESP32 ($host)...", connected = false, auth = false)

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
                    if (!isCurrent(webSocket, generation)) return
                    clearSocket(webSocket, generation)
                    updateServiceStatus("انقطع الاتصال مع ESP32", connected = false, auth = false)
                    showStatusNotification("انقطع الاتصال", "فقد الاتصال مع جهاز ESP32")
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (!isCurrent(webSocket, generation)) return
                    clearSocket(webSocket, generation)
                    Log.e(TAG, "WebSocket failure", t)
                    updateServiceStatus("فشل الاتصال - جاري إعادة البحث التلقائي عن ESP32...", connected = false, auth = false)
                    
                    Thread {
                        try {
                            val discovered = kotlinx.coroutines.runBlocking { Esp32Discovery.find(applicationContext) }
                            if (!discovered.isNullOrBlank() && discovered != host) {
                                Log.i(TAG, "Auto-discovered new ESP32 IP: $discovered (old: $host)")
                                host = discovered
                                try {
                                    securePreferences.save(host, token)
                                } catch (_: Exception) {}
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Auto-discovery error on failure", e)
                        }
                        handler.post {
                            scheduleReconnect()
                        }
                    }.start()
                }
            }
        )

        socket = newSocket
        if (newSocket != null) {
            val timeoutTask = Runnable {
                if (isCurrent(newSocket, generation) && !authenticated) {
                    Log.w(TAG, "ESP32 authentication timed out; rediscovering and reconnecting")
                    clearSocket(newSocket, generation)
                    newSocket.cancel()
                    
                    Thread {
                        try {
                            val discovered = kotlinx.coroutines.runBlocking { Esp32Discovery.find(applicationContext) }
                            if (!discovered.isNullOrBlank() && discovered != host) {
                                host = discovered
                                try {
                                    securePreferences.save(host, token)
                                } catch (_: Exception) {}
                            }
                        } catch (_: Exception) {}
                        handler.post {
                            scheduleReconnect()
                        }
                    }.start()
                }
            }
            authenticationTimeoutTask = timeoutTask
            handler.postDelayed(timeoutTask, 10000L)
        }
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
            authenticationTimeoutTask?.let { handler.removeCallbacks(it) }
            authenticationTimeoutTask = null
        }
    }

    // ---------------- MESSAGE HANDLING ----------------

    private fun handleMessage(webSocket: WebSocket, text: String) {
        val trimmed = text.trim()
        if (trimmed == "PONG") {
            lastPongTime = System.currentTimeMillis()
            return
        }

        // Handle plain text protocol from ESP32
        if (!trimmed.startsWith("{")) {
            when {
                trimmed == "AUTH_OK" || trimmed == "OK" -> {
                    authenticated = true
                    authenticationTimeoutTask?.let { handler.removeCallbacks(it) }
                    authenticationTimeoutTask = null
                    reconnectDelay = 1000L
                    lastAuthTime = System.currentTimeMillis()
                    lastPongTime = lastAuthTime

                    updateServiceStatus("متصل بنجاح - نظام الحماية نشط", connected = true, auth = true)
                    showStatusNotification("اتصال ناجح", "تم الاتصال بنجاح بـ ESP32 والمصادقة بنجاح ✅")

                    startHeartbeat()
                    webSocket.send("STATUS")
                    flushPendingCommands(webSocket)
                }

                trimmed == "AUTH_FAIL" -> {
                    authenticated = false
                    updateServiceStatus("فشل التحقق من كلمة المرور", connected = true, auth = false)
                    showStatusNotification("فشل المصادقة", "كلمة مرور ESP32 غير صحيحة ❌")
                    stopMonitoring()
                }

                trimmed.startsWith("ALARM") || trimmed == "MOTION" || trimmed == "TRIGGERED" -> {
                    if (!authenticated) return
                    val fakeJson = JSONObject().apply {
                        put("sequence", System.currentTimeMillis())
                        put("boot_id", "esp32")
                    }
                    handleMotion(webSocket, fakeJson)
                }

                trimmed == "ARMED" -> {
                    updateServiceStatus("نظام الحماية مفعل (ARMED)", connected = true, auth = true)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit { putBoolean("is_armed", true) }
                }

                trimmed == "DISARMED" -> {
                    updateServiceStatus("نظام الحماية معطل (DISARMED)", connected = true, auth = true)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit { putBoolean("is_armed", false) }
                    stopSirenSound()
                }

                trimmed.startsWith("SENSOR_MODE_CONFIRMED") -> {
                    val mode = trimmed.substringAfter(":")
                    updateServiceStatus("تم تأكيد نظام الاستشعار: $mode", connected = true, auth = true)
                }
            }
            return
        }

        try {
            val json = JSONObject(trimmed)

            when (json.optString("event")) {
                "connected" -> {
                    Log.i(TAG, "Authenticating...")
                }

                "authenticated", "auth_ok" -> {
                    authenticated = true
                    authenticationTimeoutTask?.let { handler.removeCallbacks(it) }
                    authenticationTimeoutTask = null
                    reconnectDelay = 1000L
                    lastAuthTime = System.currentTimeMillis()
                    lastPongTime = lastAuthTime

                    updateServiceStatus("متصل بنجاح - نظام الحماية نشط", connected = true, auth = true)
                    showStatusNotification("اتصال ناجح", "تم الاتصال بنجاح بـ ESP32 والمصادقة بنجاح ✅")

                    startHeartbeat()
                    webSocket.send("STATUS")
                    flushPendingCommands(webSocket)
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

                "status_update" -> {
                    val isArmed = json.optBoolean("armed", false)
                    val isAlarmActive = json.optBoolean("alarm", false)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit {
                        putBoolean("is_armed", isArmed)
                        putBoolean("motion_alert_active", isAlarmActive)
                    }

                    val message = when {
                        isAlarmActive -> "إنذار حركة فعال"
                        isArmed -> "نظام الحماية مفعل (ARMED)"
                        else -> "متصل - الحماية معطلة"
                    }
                    updateServiceStatus(message, connected = true, auth = true)
                    if (isAlarmActive) {
                        if (alarmMediaPlayer?.isPlaying != true) playSirenSound()
                    } else {
                        stopSirenSound()
                    }
                }

                "armed" -> {
                    updateServiceStatus("نظام الحماية مفعل (ARMED)", connected = true, auth = true)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit {
                        putBoolean(
                            "is_armed",
                            true
                        )
                    }
                }

                "disarmed" -> {
                    updateServiceStatus("نظام الحماية معطل (DISARMED)", connected = true, auth = true)
                    getSharedPreferences("service_state", MODE_PRIVATE).edit {
                        putBoolean(
                            "is_armed",
                            false
                        )
                    }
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
            getSharedPreferences("service_state", MODE_PRIVATE).edit {
                putBoolean("motion_alert_active", true)
            }

            // Heavy Phone Vibration
            startHeavyVibration()

            // FORCE MAXIMUM ALARM VOLUME
            val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)

            val settingsPrefs = getSharedPreferences("alarm_settings", MODE_PRIVATE)
            var soundType = settingsPrefs.getString("alarm_sound_type", null)
            var customUriStr = settingsPrefs.getString("alarm_custom_uri", null)

            if (soundType.isNullOrBlank()) {
                val defaultPrefs = getSharedPreferences("settings_default_device", MODE_PRIVATE)
                soundType = defaultPrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT"
                customUriStr = defaultPrefs.getString("alarm_custom_uri", null)
            }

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
                .edit {
                    putBoolean("motion_alert_active", false)
                }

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
                if (System.currentTimeMillis() - lastPongTime > 20000L ||
                    socket?.send("PING") != true
                ) {
                    Log.w(TAG, "ESP32 heartbeat timed out; reconnecting")
                val currentSocket = socket
                if (currentSocket != null) {
                    clearSocket(currentSocket, connectionGeneration)
                    currentSocket.cancel()
                }
                scheduleReconnect()
                    return
                }
                acquireWakeLock()
                handler.postDelayed(this, 5000)
            }
        }

        heartbeatTask = task
        handler.post(task)
    }

    // ---------------- COMMANDS ----------------

    private fun sendCommand(command: String) {
        val allowed = setOf(
            "ARM",
            "DISARM",
            "SILENCE",
            "STATUS",
            "BUZZER_ON",
            "BUZZER_OFF",
            "STOP_TUNE",
            "AUTO_BUZZER_ON",
            "AUTO_BUZZER_OFF"
        )
        val tuneCommand = command.substringAfter(':', "")
        val isTuneCommand = (command.startsWith("PLAY_TUNE:") ||
            command.startsWith("SET_ALARM_TUNE:")) &&
            BuzzerTune.entries.any { it.id == tuneCommand }
        if (command !in allowed && !isTuneCommand) return

        if (command == "SILENCE" || command == "BUZZER_OFF") {
            stopSirenSound()
        }

        if (!running) {
            pendingCommands.offer(command)
            val saved = securePreferences.load()
            if (saved == null) {
                pendingCommands.clear()
                updateServiceStatus("لا توجد بيانات جهاز محفوظة لإعادة الاتصال", connected = false, auth = false)
                stopSelf()
                return
            }
            val startIntent = Intent(this, AlarmSocketService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_HOST, saved.first)
                putExtra(EXTRA_TOKEN, saved.second)
            }
            onStartCommand(startIntent, 0, 0)
            return
        }

        if (!authenticated) {
            pendingCommands.offer(command)
            return
        }

        if (socket?.send(command) != true) {
            pendingCommands.offer(command)
            reconnectNow()
        }
    }

    private fun flushPendingCommands(webSocket: WebSocket) {
        while (true) {
            val command = pendingCommands.poll() ?: return
            if (!webSocket.send(command)) {
                pendingCommands.offer(command)
                reconnectNow()
                return
            }
        }
    }

    // ---------------- RECONNECT ----------------

    @Synchronized
    private fun scheduleReconnect() {
        if (!running || reconnectTask != null) return

        authenticated = false
        heartbeatTask?.let { handler.removeCallbacks(it) }

        updateServiceStatus("انقطع الاتصال - جاري التوصيل التلقائي...", connected = false, auth = false)

        val delay = reconnectDelay + (reconnectDelay / 5 * kotlin.random.Random.nextDouble()).toLong()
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

    @Synchronized
    private fun reconnectNow() {
        if (!running) return

        reconnectTask?.let { handler.removeCallbacks(it) }
        heartbeatTask?.let { handler.removeCallbacks(it) }
        authenticationTimeoutTask?.let { handler.removeCallbacks(it) }
        reconnectTask = null
        heartbeatTask = null
        authenticationTimeoutTask = null
        authenticated = false
        connectionGeneration++

        val previousSocket = socket
        socket = null
        previousSocket?.cancel()

        reconnectDelay = 1000L
        connect()
    }

    // ---------------- STOP ----------------

    @Synchronized
    private fun stopMonitoring() {
        running = false
        authenticated = false
        pendingCommands.clear()
        saveMonitoringState(false, connected = false, auth = false)
        stopSirenSound()
        releaseWakeLock()

        reconnectTask?.let { handler.removeCallbacks(it) }
        heartbeatTask?.let { handler.removeCallbacks(it) }
        authenticationTimeoutTask?.let { handler.removeCallbacks(it) }

        reconnectTask = null
        heartbeatTask = null
        authenticationTimeoutTask = null
        connectionGeneration++

        socket?.close(1000, "Stopped")
        socket = null

        client?.dispatcher?.cancelAll()
        cancelWatchdog(this)
        updateServiceStatus("المراقبة متوقفة", connected = false, auth = false)

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        val prefs = getSharedPreferences("service_state", MODE_PRIVATE)
        val isMonitoringActive = prefs.getBoolean("is_monitoring", false)

        if (isMonitoringActive && running) {
            Log.w(TAG, "onDestroy called while monitoring is active! Scheduling immediate restart...")
            scheduleImmediateRestart(this)
        }

        running = false
        authenticated = false
        stopSirenSound()
        releaseWakeLock()

        handler.post {
            handler.removeCallbacksAndMessages(null)
        }
        socket?.cancel()
        socket = null

        client?.dispatcher?.cancelAll()
        authenticationTimeoutTask?.let { handler.removeCallbacks(it) }
        authenticationTimeoutTask = null
        networkCallback?.let {
            try {
                (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager)
                    .unregisterNetworkCallback(it)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Network callback was already unregistered", e)
            }
        }
        networkCallback = null

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
