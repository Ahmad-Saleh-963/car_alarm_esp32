package com.ahmad.esp32alarm
import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.ahmad.esp32alarm.model.BuzzerTune
import com.ahmad.esp32alarm.model.EspDevice
import com.ahmad.esp32alarm.model.SensorType
import com.ahmad.esp32alarm.model.getWiringInfo
import com.ahmad.esp32alarm.service.AlarmSocketService
import com.ahmad.esp32alarm.storage.SecurePreferences
import com.ahmad.esp32alarm.ui.components.LiquidGlassBackgroundMesh
import com.ahmad.esp32alarm.ui.components.LiquidGlassCard
import com.ahmad.esp32alarm.ui.theme.MithaqLiquidGlassTheme
import com.ahmad.esp32alarm.ui.theme.MithaqTokens
import com.ahmad.esp32alarm.utils.AutoStartHelper
import com.ahmad.esp32alarm.utils.Esp32Discovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

class MainActivity : ComponentActivity() {

    private lateinit var securePreferences: SecurePreferences

    @SuppressLint("UseKtx")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        securePreferences = SecurePreferences(this)
        val serviceState = getSharedPreferences("service_state", MODE_PRIVATE)
        if (serviceState.getBoolean("is_monitoring", false)) {
            val savedCredentials = securePreferences.load()
            if (savedCredentials != null) {
                startMonitoring(
                    savedCredentials.first,
                    savedCredentials.second,
                    AlarmSocketService.ACTION_ENSURE_CONNECTION
                )
            } else {
                serviceState.edit {
                    putBoolean("is_monitoring", false)
                    putBoolean("is_connected", false)
                    putBoolean("is_authenticated", false)
                    putString("status", "بيانات الجهاز غير متاحة؛ أعد إضافته")
                }
            }
        }

        val initialMotionAlert = intent?.getBooleanExtra("is_motion_alert", false) == true
        if (initialMotionAlert) {
            getSharedPreferences("service_state", MODE_PRIVATE)
                .edit {
                    putBoolean("motion_alert_active", true)
                }
        }

        setContent {
            MithaqLiquidGlassTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    LiquidGlassBackgroundMesh {
                        AlarmDashboard(
                            onStart = { host, token ->
                                startMonitoring(host, token)
                            },
                            onStop = {
                                stopMonitoring()
                            },
                            onCommand = { command ->
                                sendCommand(command)
                            }
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("UseKtx")
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("is_motion_alert", false)) {
            getSharedPreferences("service_state", MODE_PRIVATE)
                .edit {
                    putBoolean("motion_alert_active", true)
                }
        }
    }

    private fun startMonitoring(
        host: String,
        token: String,
        action: String = AlarmSocketService.ACTION_START
    ) {
        getSharedPreferences("service_state", MODE_PRIVATE).edit {
            putBoolean("is_monitoring", true)
        }
        val intent = Intent(this, AlarmSocketService::class.java).apply {
            this.action = action
            putExtra(AlarmSocketService.EXTRA_HOST, host)
            putExtra(AlarmSocketService.EXTRA_TOKEN, token)
        }
        try {
            ContextCompat.startForegroundService(this, intent)
        } catch (e: RuntimeException) {
            Log.e("MainActivity", "Unable to start the ESP32 monitoring service", e)
            getSharedPreferences("service_state", MODE_PRIVATE).edit {
                putBoolean("is_monitoring", false)
                putBoolean("is_connected", false)
                putBoolean("is_authenticated", false)
                putString("status", "تعذر بدء خدمة المراقبة")
            }
            Toast.makeText(
                this,
                "تعذر بدء المراقبة. افتح التطبيق واسمح بالإشعارات والتشغيل في الخلفية.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun stopMonitoring() {
        getSharedPreferences("service_state", MODE_PRIVATE).edit {
            putBoolean("is_monitoring", false)
            putBoolean("is_connected", false)
            putBoolean("is_authenticated", false)
            putString("status", "المراقبة متوقفة")
        }
        val intent = Intent(this, AlarmSocketService::class.java).apply {
            action = AlarmSocketService.ACTION_STOP
        }
        startService(intent)
    }

    private fun sendCommand(command: String) {
        val intent = Intent(this, AlarmSocketService::class.java).apply {
            action = AlarmSocketService.ACTION_COMMAND
            putExtra(AlarmSocketService.EXTRA_COMMAND, command)
        }
        startService(intent)
    }
}

enum class LogType {
    INFO, SUCCESS, WARNING, ERROR, ESP_DISCOVERED
}

data class LogEntry(
    val timestamp: String,
    val message: String,
    val type: LogType = LogType.INFO
)

private fun canShowMonitoringNotification(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    return manager.areNotificationsEnabled() && manager.getNotificationChannel(AlarmSocketService.CHANNEL_SERVICE)?.importance !=
            NotificationManager.IMPORTANCE_NONE
}

private fun isValidEspHost(value: String): Boolean {
    val host = value.trim()
    if (host.isEmpty() || host.length > 253 ||
        !host.matches(Regex("^[A-Za-z0-9.-]+$")) ||
        host.startsWith(".") || host.endsWith(".") || host.contains("..")
    ) return false

    val parts = host.split(".")
    return !parts.all { it.toIntOrNull() != null } || parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
}

@SuppressLint("BatteryLife", "UseKtx", "UnusedBoxWithConstraintsScope")
@Composable
fun AlarmDashboard(
    onStart: (String, String) -> Unit,
    onStop: () -> Unit,
    onCommand: (String) -> Unit
) {
    val context = LocalContext.current
    val securePrefs = remember { SecurePreferences(context) }
    val serviceStatePrefs = remember { context.getSharedPreferences("service_state", Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()

    var devices by remember { mutableStateOf(securePrefs.loadDevices()) }
    val activeCredentials = remember { securePrefs.load() }
    var selectedDevice by remember {
        mutableStateOf(
            devices.firstOrNull {
                activeCredentials?.let { credentials ->
                    it.host == credentials.first && it.token == credentials.second
                } == true
            } ?: devices.firstOrNull()
        )
    }

    // PER-DEVICE PREFERENCES SCOPING
    val deviceKey = selectedDevice?.id ?: "default_device"
    val devicePrefs = remember(deviceKey) { context.getSharedPreferences("settings_$deviceKey", Context.MODE_PRIVATE) }

    var hostInput by remember { mutableStateOf(selectedDevice?.host.orEmpty()) }
    var tokenInput by remember { mutableStateOf(selectedDevice?.token.orEmpty()) }
    var passwordVisible by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var scanStatusMessage by remember { mutableStateOf("") }
    var scanFoundIp by remember { mutableStateOf(false) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showWiringGuideDialog by remember { mutableStateOf(false) }
    var activeWiringGuideSensorType by remember { mutableStateOf<SensorType?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<EspDevice?>(null) }
    var devicePendingDeletion by remember { mutableStateOf<EspDevice?>(null) }
    var selectedDeviceForActions by remember { mutableStateOf<EspDevice?>(null) }

    var currentSoundType by remember { mutableStateOf(devicePrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT") }
    var customSoundName by remember { mutableStateOf(devicePrefs.getString("alarm_custom_name", "غير محدد") ?: "غير محدد") }
    var selectedBuzzerTune by remember {
        mutableStateOf(BuzzerTune.fromId(devicePrefs.getString("esp_buzzer_tune", BuzzerTune.ALARM.id)))
    }
    var autoBuzzerState by remember { mutableStateOf(devicePrefs.getBoolean("auto_buzzer", true)) }
    var showLogsState by remember { mutableStateOf(devicePrefs.getBoolean("show_activity_logs", true)) }

    // Synchronize UI when switching devices
    LaunchedEffect(deviceKey) {
        currentSoundType = devicePrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT"
        customSoundName = devicePrefs.getString("alarm_custom_name", "غير محدد") ?: "غير محدد"
        selectedBuzzerTune = BuzzerTune.fromId(devicePrefs.getString("esp_buzzer_tune", BuzzerTune.ALARM.id))
        autoBuzzerState = devicePrefs.getBoolean("auto_buzzer", true)
        showLogsState = devicePrefs.getBoolean("show_activity_logs", true)
        selectedDevice?.let {
            hostInput = it.host
            tokenInput = it.token
        }
    }

    val updateAlarmSoundSetting: (String, String?, String?) -> Unit = { soundType, uriStr, nameStr ->
        devicePrefs.edit {
            putString("alarm_sound_type", soundType)
            if (uriStr != null) putString("alarm_custom_uri", uriStr)
            if (nameStr != null) putString("alarm_custom_name", nameStr)
        }
        val globalPrefs = context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE)
        globalPrefs.edit {
            putString("alarm_sound_type", soundType)
            if (uriStr != null) putString("alarm_custom_uri", uriStr)
            if (nameStr != null) putString("alarm_custom_name", nameStr)
        }
        currentSoundType = soundType
        if (nameStr != null) customSoundName = nameStr
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}

            val name = uri.lastPathSegment ?: "ملف صوتي مخصص"
            updateAlarmSoundSetting("CUSTOM", uri.toString(), name)
            Toast.makeText(context, "✅ تم حفظ الملف الصوتي بنجاح: $name", Toast.LENGTH_SHORT).show()
        }
    }

    var monitoring by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_monitoring", false)) }
    var isConnected by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_connected", false)) }
    var isAuthenticated by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_authenticated", false)) }
    var serviceStatus by remember { mutableStateOf(serviceStatePrefs.getString("status", "المراقبة متوقفة") ?: "المراقبة متوقفة") }
    var activityLogs by remember { mutableStateOf(listOf<LogEntry>()) }
    var showEmergencyAlert by remember { mutableStateOf(serviceStatePrefs.getBoolean("motion_alert_active", false)) }
    var isArmed by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_armed", false)) }

    LaunchedEffect(isAuthenticated, monitoring, deviceKey, selectedBuzzerTune) {
        if (monitoring && isAuthenticated) {
            onCommand("SET_ALARM_TUNE:${selectedBuzzerTune.id}")
        }
    }

    fun addLog(message: String, type: LogType = LogType.INFO) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        activityLogs = (listOf(LogEntry(timestamp, message, type)) + activityLogs).take(5)
    }

    fun persistDeviceList(updated: List<EspDevice>): Boolean {
        return try {
            securePrefs.saveDevices(updated)
            devices = updated
            true
        } catch (_: IllegalStateException) {
            Toast.makeText(context, "تعذر حفظ قائمة الأجهزة؛ تحقق من مساحة التخزين وأعد المحاولة.", Toast.LENGTH_LONG).show()
            false
        }
    }

    fun persistActiveCredentials(host: String, token: String): Boolean {
        return try {
            securePrefs.save(host, token)
            true
        } catch (_: IllegalStateException) {
            Toast.makeText(context, "تعذر حفظ بيانات الاتصال المشفرة.", Toast.LENGTH_LONG).show()
            false
        }
    }

    fun setArmedState(targetArmed: Boolean) {
        if (!monitoring || !isAuthenticated) return
        isArmed = targetArmed
        serviceStatePrefs.edit().putBoolean("is_armed", targetArmed).apply()
        if (targetArmed) {
            onCommand("ARM")
            addLog("تفعيل الحماية (ARM)", LogType.SUCCESS)
        } else {
            onCommand("DISARM")
            addLog("تعطيل الحماية (DISARM)", LogType.WARNING)
        }
    }

    // INSTANT REAL-TIME BROADCAST RECEIVER (0ms LATENCY)
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == AlarmSocketService.ACTION_STATUS_UPDATE) {
                    val newStatus = intent.getStringExtra("status") ?: serviceStatus
                    val connected = intent.getBooleanExtra("is_connected", false)
                    val auth = intent.getBooleanExtra("is_authenticated", false)

                    serviceStatus = newStatus
                    isConnected = connected
                    isAuthenticated = auth
                }
            }
        }
        val filter = IntentFilter(AlarmSocketService.ACTION_STATUS_UPDATE)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {}
        }
    }

    // Fast polling fallback loop
    LaunchedEffect(Unit) {
        var lastStatus = ""
        while (true) {
            val isRunning = serviceStatePrefs.getBoolean("is_monitoring", false)
            val currentStatus = serviceStatePrefs.getString("status", if (isRunning) "جاري الاتصال..." else "المراقبة متوقفة") ?: "المراقبة متوقفة"
            val connected = serviceStatePrefs.getBoolean("is_connected", false)
            val auth = serviceStatePrefs.getBoolean("is_authenticated", false)
            val motionActive = serviceStatePrefs.getBoolean("motion_alert_active", false)
            val armedState = serviceStatePrefs.getBoolean("is_armed", false)

            if (monitoring != isRunning) monitoring = isRunning
            if (isConnected != connected) isConnected = connected
            if (isAuthenticated != auth) isAuthenticated = auth
            if (showEmergencyAlert != motionActive) showEmergencyAlert = motionActive
            if (isArmed != armedState) isArmed = armedState

            if (currentStatus != lastStatus) {
                serviceStatus = currentStatus
                val logType = when {
                    currentStatus.contains("متصل") || currentStatus.contains("مفعل") -> LogType.SUCCESS
                    currentStatus.contains("حركة") || currentStatus.contains("تحذير") -> LogType.ERROR
                    currentStatus.contains("انقطع") || currentStatus.contains("فشل") -> LogType.WARNING
                    else -> LogType.INFO
                }
                addLog(currentStatus, logType)
                lastStatus = currentStatus
            }
            delay(500.milliseconds)
        }
    }

    suspend fun scanForEsp32(): String? {
        if (isScanning) return null
        isScanning = true
        scanStatusMessage = "جاري البحث في الشبكة..."
        scanFoundIp = false
        addLog("جاري البحث عن الحساس...", LogType.INFO)

        try {
            val foundIp = Esp32Discovery.find(context)
            if (foundIp != null) {
                scanFoundIp = true
                scanStatusMessage = "تم العثور على الجهاز: $foundIp"
                addLog("🎯 تم اكتشاف ESP32 تلقائياً: $foundIp", LogType.ESP_DISCOVERED)
            } else {
                scanStatusMessage = "لم يُعثر عليه في شبكة Wi-Fi الحالية؛ تحقق من الشبكة أو أدخل IP يدويًا"
                addLog("لم يتم اكتشاف ESP32 على الشبكة المحلية", LogType.WARNING)
            }
            return foundIp
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            scanStatusMessage = "تعذر البحث على الشبكة: ${e.localizedMessage ?: "خطأ في الاتصال"}"
            addLog(scanStatusMessage, LogType.ERROR)
            return null
        } catch (_: SecurityException) {
            scanStatusMessage = "التطبيق غير مسموح له بالبحث على الشبكة المحلية"
            addLog(scanStatusMessage, LogType.ERROR)
            return null
        } finally {
            isScanning = false
        }
    }

    fun startService() {
        val host = hostInput.trim()
        val token = tokenInput.trim()
        if (!isValidEspHost(host) || token.isBlank()) {
            Toast.makeText(context, "أدخل عنوان IP أو اسم مضيف صالحًا وكلمة مرور الجهاز.", Toast.LENGTH_LONG).show()
            return
        }
        if (!canShowMonitoringNotification(context)) {
            Toast.makeText(
                context,
                "فعّل إشعارات التطبيق أولاً ليبقى إشعار المراقبة ظاهرًا.",
                Toast.LENGTH_LONG
            ).show()
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
            return
        }

        selectedDevice?.let { current ->
            if (current.host != host || current.token != token) {
                val updatedDevice = current.copy(host = host, token = token)
                val updatedList = devices.map { if (it.id == current.id) updatedDevice else it }
                if (!persistDeviceList(updatedList)) return
                selectedDevice = updatedDevice
            }
        } ?: run {
            val newDevice = EspDevice(name = "جهاز ESP32", host = host, token = token)
            if (!persistDeviceList(devices + newDevice)) return
            selectedDevice = newDevice
        }
        if (!persistActiveCredentials(host, token)) return

        devicePrefs.edit { putBoolean("is_monitoring", true) }
        serviceStatePrefs.edit { putBoolean("is_monitoring", true) }
        onStart(host, token)
        monitoring = true
        addLog("بدء المراقبة للـ ESP32: $host", LogType.INFO)
    }

    fun stopServiceManually() {
        devicePrefs.edit { putBoolean("is_monitoring", false) }
        serviceStatePrefs.edit {
            putBoolean("is_monitoring", false)
            putBoolean("is_connected", false)
            putBoolean("is_authenticated", false)
            putString("status", "المراقبة متوقفة")
        }
        onStop()
        monitoring = false
        isConnected = false
        isAuthenticated = false
        serviceStatus = "المراقبة متوقفة"
        addLog("تم إيقاف المراقبة يدوياً", LogType.WARNING)
    }

    fun activateDevice(device: EspDevice) {
        if (!persistActiveCredentials(device.host, device.token)) return
        selectedDevice = device
        hostInput = device.host
        tokenInput = device.token
        if (monitoring) {
            isConnected = false
            isAuthenticated = false
            serviceStatus = "جاري الاتصال بـ ${device.name}..."
            serviceStatePrefs.edit {
                putBoolean("is_connected", false)
                putBoolean("is_authenticated", false)
            }
            onStart(device.host, device.token)
            addLog("تبديل الاتصال إلى ${device.name}", LogType.INFO)
        }
    }

    fun deleteDevice(device: EspDevice) {
        val wasSelected = selectedDevice?.id == device.id
        val updated = devices.filterNot { it.id == device.id }
        if (!persistDeviceList(updated)) return

        if (wasSelected) {
            val nextDevice = updated.firstOrNull()
            selectedDevice = nextDevice
            if (nextDevice == null) {
                hostInput = ""
                tokenInput = ""
                securePrefs.clearActive()
                if (monitoring) stopServiceManually()
            } else {
                hostInput = nextDevice.host
                tokenInput = nextDevice.token
                persistActiveCredentials(nextDevice.host, nextDevice.token)
                if (monitoring) {
                    isConnected = false
                    isAuthenticated = false
                    serviceStatePrefs.edit {
                        putBoolean("is_connected", false)
                        putBoolean("is_authenticated", false)
                    }
                    onStart(nextDevice.host, nextDevice.token)
                }
            }
        }
        devicePendingDeletion = null
        editingDevice = null
        addLog("تم حذف الجهاز: ${device.name}", LogType.WARNING)
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startService()
        } else {
            Toast.makeText(
                context,
                "يلزم السماح بالإشعارات لعرض حالة المراقبة الدائمة.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            !monitoring -> MithaqTokens.SecondaryText
            isAuthenticated -> MithaqTokens.Success
            isConnected -> MithaqTokens.PrimaryBlue
            serviceStatus.contains("حركة") -> MithaqTokens.Error
            else -> MithaqTokens.Warning
        },
        label = "statusColor"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isCompact = maxWidth < 400.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isCompact) 10.dp else 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            // Liquid Glass Header Pill Bar
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.4f),
                shape = RoundedCornerShape(MithaqTokens.CornerRadiusPill),
                elevation = MithaqTokens.ElevationLow
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isCompact) 10.dp else 16.dp, vertical = 8.dp)
                ) {
                    val compactHeader = maxWidth < 400.dp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeaderBrand(modifier = Modifier.weight(1f), compact = compactHeader)

                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MithaqTokens.PrimaryBlue)
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "الإعدادات",
                                tint = MithaqTokens.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Box(Modifier.width(2.dp))

                        IconButton(
                            onClick = {
                                activeWiringGuideSensorType = selectedDevice?.sensorType ?: SensorType.MOTION_THERMAL
                                showWiringGuideDialog = true
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE2E8F0).copy(alpha = 0.95f))
                        ) {
                            Icon(
                                Icons.Default.Memory,
                                contentDescription = "دليل التوصيل والكود",
                                tint = MithaqTokens.PrimaryBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(Modifier.width(2.dp))

                        IconButton(
                            onClick = { showAddDeviceDialog = true },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFE2E8F0).copy(alpha = 0.95f))
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "إضافة جهاز",
                                tint = MithaqTokens.PrimaryBlue,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Fleet Devices Selector Strip
            if (devices.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(devices, key = { it.id }) { dev ->
                        val isSelected = selectedDevice?.id == dev.id
                        LiquidGlassCard(
                            onClick = { activateDevice(dev) },
                            onLongClick = { selectedDeviceForActions = dev },
                            shape = RoundedCornerShape(14.dp),
                            customBorderColor = if (isSelected) MithaqTokens.PrimaryBlue else null,
                            elevation = if (isSelected) MithaqTokens.ElevationLow else 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected && isAuthenticated -> MithaqTokens.Success
                                                isSelected && monitoring -> MithaqTokens.Warning
                                                else -> MithaqTokens.MutedText
                                            }
                                        )
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = dev.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isSelected) MithaqTokens.PrimaryText else MithaqTokens.SecondaryText
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = dev.host,
                                            fontSize = 10.sp,
                                            color = MithaqTokens.SecondaryText
                                        )
                                        Text(
                                            text = "•",
                                            fontSize = 10.sp,
                                            color = MithaqTokens.MutedText
                                        )
                                        Text(
                                            text = when (dev.sensorType) {
                                                SensorType.MOTION_THERMAL -> "👁️ حركة"
                                                SensorType.VIBRATION -> "⚡ اهتزاز"
                                                SensorType.DUAL_MOTION_VIBRATION -> "🛡️ مزدوج"
                                                else -> "📡 حساس"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MithaqTokens.PrimaryBlue
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                IconButton(
                                    onClick = { selectedDeviceForActions = dev },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "خيارات الجهاز",
                                        tint = MithaqTokens.SecondaryText.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Text(
                    "أضف جهاز ESP32 لبدء المراقبة وإدارة اتصالاتك.",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    color = MithaqTokens.SecondaryText,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(14.dp))

            // Hero Status Card (Real-Time Connection Status)
            HeroStatusCard(
                monitoring = monitoring,
                serviceStatus = serviceStatus,
                statusColor = statusColor
            )

            Spacer(Modifier.height(14.dp))

            // =========================================================================
            // STUNNING DYNAMIC SECURITY TOGGLE & STATUS REFRESH (Responsive)
            // =========================================================================
            val toggleColor by animateColorAsState(
                targetValue = if (isArmed) MithaqTokens.Success else MithaqTokens.Warning,
                animationSpec = tween(MithaqTokens.AnimDurationNormal),
                label = "toggleColor"
            )
            val toggleTitle = if (isArmed) "الحماية مفعلة ونشطة" else "الحماية معطلة"
            val toggleSubtitle = if (isArmed) "اضغط للتبديل (مؤمن بالكامل)" else "اضغط لتفعيل الحماية الآن"
            val toggleIcon = if (isArmed) Icons.Default.Shield else Icons.Default.LockOpen

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWideScreen = maxWidth >= 560.dp

                if (isWideScreen) {
                    // Wide / Tablet Screen Layout: Side-by-Side Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Dynamic Security Toggle Card (Side A)
                        LiquidGlassCard(
                            onClick = {
                                if (monitoring && isAuthenticated) {
                                    setArmedState(!isArmed)
                                }
                            },
                            enabled = monitoring && isAuthenticated,
                            shape = RoundedCornerShape(20.dp),
                            customBorderColor = toggleColor,
                            modifier = Modifier
                                .weight(1.3f)
                                .height(64.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(toggleColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = toggleIcon,
                                            contentDescription = null,
                                            tint = toggleColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    Column {
                                        Text(
                                            text = toggleTitle,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (monitoring && isAuthenticated) MithaqTokens.PrimaryText else MithaqTokens.SecondaryText
                                        )
                                        Text(
                                            text = toggleSubtitle,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MithaqTokens.SecondaryText
                                        )
                                    }
                                }

                                Switch(
                                    checked = isArmed,
                                    onCheckedChange = { checked ->
                                        setArmedState(checked)
                                    },
                                    enabled = monitoring && isAuthenticated,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MithaqTokens.White,
                                        checkedTrackColor = MithaqTokens.Success,
                                        uncheckedThumbColor = MithaqTokens.White,
                                        uncheckedTrackColor = MithaqTokens.MutedText
                                    )
                                )
                            }
                        }

                        // Status Refresh Card (Side B)
                        ModernGridCard(
                            title = "تحديث الحالة",
                            subtitle = "STATUS",
                            icon = Icons.Default.Refresh,
                            color = MithaqTokens.PrimaryBlue,
                            enabled = monitoring && isAuthenticated,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp),
                            onClick = {
                                onCommand("STATUS")
                                addLog("تحديث الحالة", LogType.INFO)
                            }
                        )
                    }
                } else {
                    // Small / Phone Screen Layout: Stacked Vertically
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Dynamic Security Toggle Card
                        LiquidGlassCard(
                            onClick = {
                                if (monitoring && isAuthenticated) {
                                    setArmedState(!isArmed)
                                }
                            },
                            enabled = monitoring && isAuthenticated,
                            shape = RoundedCornerShape(20.dp),
                            customBorderColor = toggleColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(toggleColor.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = toggleIcon,
                                            contentDescription = null,
                                            tint = toggleColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(Modifier.width(14.dp))

                                    Column {
                                        Text(
                                            text = toggleTitle,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (monitoring && isAuthenticated) MithaqTokens.PrimaryText else MithaqTokens.SecondaryText
                                        )
                                        Spacer(Modifier.height(1.dp))
                                        Text(
                                            text = toggleSubtitle,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MithaqTokens.SecondaryText
                                        )
                                    }
                                }

                                Switch(
                                    checked = isArmed,
                                    onCheckedChange = { checked ->
                                        setArmedState(checked)
                                    },
                                    enabled = monitoring && isAuthenticated,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MithaqTokens.White,
                                        checkedTrackColor = MithaqTokens.Success,
                                        uncheckedThumbColor = MithaqTokens.White,
                                        uncheckedTrackColor = MithaqTokens.MutedText
                                    )
                                )
                            }
                        }

                        // Status Refresh Card
                        ModernGridCard(
                            title = "تحديث الحالة",
                            subtitle = "STATUS",
                            icon = Icons.Default.Refresh,
                            color = MithaqTokens.PrimaryBlue,
                            enabled = monitoring && isAuthenticated,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                onCommand("STATUS")
                                addLog("تحديث الحالة", LogType.INFO)
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // =========================================================================
            // LIVE SENSOR SYSTEM MODE SELECTOR (DYNAMIC REAL-TIME CONTROL)
            // =========================================================================
            selectedDevice?.let { currentDev ->
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.35f),
                    elevation = MithaqTokens.ElevationLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MithaqTokens.PrimaryBlue.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Memory,
                                        contentDescription = null,
                                        tint = MithaqTokens.PrimaryBlue,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        "نظام الاستشعار المباشر بالجهاز",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MithaqTokens.PrimaryText
                                    )
                                    Text(
                                        "اختر النظام الفعّال للتحكم الفوري بالـ ESP32",
                                        fontSize = 9.sp,
                                        color = MithaqTokens.SecondaryText
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    activeWiringGuideSensorType = currentDev.sensorType
                                    showWiringGuideDialog = true
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = "دليل التوصيل والكود",
                                    tint = MithaqTokens.PrimaryBlue,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFE2E8F0).copy(alpha = 0.65f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            listOf(
                                SensorType.MOTION_THERMAL to "👁️ حركة (PIR)",
                                SensorType.VIBRATION to "⚡ اهتزاز (SW420)",
                                SensorType.DUAL_MOTION_VIBRATION to "🛡️ نظام مزدوج"
                            ).forEach { (sensorType, title) ->
                                val isSelected = currentDev.sensorType == sensorType
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) MithaqTokens.PrimaryBlue else Color.Transparent
                                        )
                                        .clickable {
                                            if (currentDev.sensorType != sensorType) {
                                                val updatedDev = currentDev.copy(sensorType = sensorType)
                                                val updatedList = devices.map { if (it.id == currentDev.id) updatedDev else it }
                                                if (persistDeviceList(updatedList)) {
                                                    selectedDevice = updatedDev
                                                    if (monitoring && isAuthenticated) {
                                                        onCommand("SET_SENSOR_MODE:${sensorType.id}")
                                                    }
                                                    addLog("تم تحويل نظام الاستشعار المباشر إلى: ${sensorType.displayName}", LogType.SUCCESS)
                                                    Toast.makeText(context, "تم تحويل النظام الفعال إلى: ${sensorType.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        title,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MithaqTokens.White else MithaqTokens.PrimaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ESP32 Buzzer Tune Control
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                customBorderColor = MithaqTokens.Error.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MithaqTokens.Error.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = MithaqTokens.Error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "لوحة نغمات الزمور المتصل",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MithaqTokens.PrimaryText
                            )
                            Text(
                                "على ESP32 مباشرة؛ اللحن يحتاج زمورًا سلبيًا (Passive)",
                                fontSize = 10.sp,
                                color = MithaqTokens.SecondaryText
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(BuzzerTune.entries) { tune ->
                            Button(
                                onClick = {
                                    selectedBuzzerTune = tune
                                    devicePrefs.edit { putString("esp_buzzer_tune", tune.id) }
                                },
                                modifier = Modifier.width(104.dp).height(44.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selectedBuzzerTune == tune) MithaqTokens.PrimaryBlue
                                    else Color(0xFFE2E8F0).copy(alpha = 0.7f)
                                )
                            ) {
                                Text(
                                    tune.label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selectedBuzzerTune == tune) MithaqTokens.White else MithaqTokens.PrimaryText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Text(
                        "${selectedBuzzerTune.label} — ${selectedBuzzerTune.description}",
                        fontSize = 10.sp,
                        color = MithaqTokens.SecondaryText
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onCommand("PLAY_TUNE:${selectedBuzzerTune.id}")
                                addLog("تشغيل نغمة ${selectedBuzzerTune.label} على ESP32", LogType.SUCCESS)
                            },
                            enabled = monitoring && isAuthenticated,
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.Error)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("تشغيل النغمة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                onCommand("STOP_TUNE")
                                addLog("إيقاف النغمة اليدوية", LogType.INFO)
                            },
                            enabled = monitoring && isAuthenticated,
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MithaqTokens.Success),
                            border = BorderStroke(MithaqTokens.BorderWidthThin, MithaqTokens.Success)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("إيقاف النغمة", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Live Events Stream (Show/Hide controlled from Settings Switch)
            if (showLogsState && activityLogs.isNotEmpty()) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MithaqTokens.PrimaryBlue)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "السجل المباشر للأحداث",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MithaqTokens.PrimaryText
                                )
                            }
                            TextButton(
                                onClick = { activityLogs = emptyList() },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text("مسح السجل", fontSize = 11.sp, color = MithaqTokens.SecondaryText)
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        activityLogs.forEach { entry ->
                            val dotColor = when (entry.type) {
                                LogType.ESP_DISCOVERED -> MithaqTokens.AmbientPurple
                                LogType.SUCCESS -> MithaqTokens.Success
                                LogType.WARNING -> MithaqTokens.Warning
                                LogType.ERROR -> MithaqTokens.Error
                                LogType.INFO -> MithaqTokens.PrimaryBlue
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = entry.timestamp,
                                    fontSize = 11.sp,
                                    color = MithaqTokens.SecondaryText,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = entry.message,
                                    fontSize = 12.sp,
                                    color = when (entry.type) {
                                        LogType.ESP_DISCOVERED -> MithaqTokens.AmbientPurple
                                        LogType.SUCCESS -> MithaqTokens.Success
                                        LogType.ERROR -> MithaqTokens.Error
                                        else -> MithaqTokens.PrimaryText
                                    },
                                    fontWeight = if (entry.type == LogType.ESP_DISCOVERED || entry.type == LogType.ERROR) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("ESP32 SECURITY HUB v3.0", color = MithaqTokens.SecondaryText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
        }
        }

        // =========================================================================
        // FULL SYSTEM & ALARM SETTINGS DIALOG (إعدادات النظام والإنذار)
        // =========================================================================
        if (showSettingsDialog) {
            val hasOverlay = Settings.canDrawOverlays(context)
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val isIgnoringBattery = powerManager.isIgnoringBatteryOptimizations(context.packageName)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notificationsEnabled = canShowMonitoringNotification(context)
            val hasNotification = notificationsEnabled &&
                (Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED)
            val hasFullScreenIntent = Build.VERSION.SDK_INT < 34 || notificationManager.canUseFullScreenIntent()

            AlertDialog(
                onDismissRequest = { showSettingsDialog = false },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                shape = RoundedCornerShape(28.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("إعدادات الجهاز والنظام", color = MithaqTokens.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { showSettingsDialog = false }) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = MithaqTokens.SecondaryText, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            // SECTION 1: DEVICE & NETWORK SETTINGS
                            Text(
                                "🌐 إعدادات الجهاز الحالي الشبكية",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MithaqTokens.PrimaryBlue
                            )

                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("عنوان الجهاز والحساب", fontSize = 12.sp, color = MithaqTokens.PrimaryText, fontWeight = FontWeight.Bold)
                                        FilledTonalButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    val foundIp = scanForEsp32()
                                                    if (foundIp != null) {
                                                        hostInput = foundIp
                                                    }
                                                }
                                            },
                                            enabled = !isScanning,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.15f)),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                        ) {
                                            if (isScanning) {
                                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp, color = MithaqTokens.PrimaryBlue)
                                                Spacer(Modifier.width(4.dp))
                                                Text("جاري...", fontSize = 11.sp, color = MithaqTokens.PrimaryText)
                                            } else {
                                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(14.dp), tint = MithaqTokens.PrimaryBlue)
                                                Spacer(Modifier.width(4.dp))
                                                Text("بحث تلقائي", fontSize = 11.sp, color = MithaqTokens.PrimaryText)
                                            }
                                        }
                                    }

                                    if (scanStatusMessage.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        LiquidGlassCard(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            customBorderColor = if (scanFoundIp) MithaqTokens.Success else MithaqTokens.Warning,
                                            elevation = 0.dp
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(if (scanFoundIp) MithaqTokens.Success else MithaqTokens.Warning)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = scanStatusMessage,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (scanFoundIp) MithaqTokens.Success else MithaqTokens.SecondaryText,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = hostInput,
                                        onValueChange = { hostInput = it },
                                        label = { Text("عنوان IP", fontSize = 11.sp) },
                                        placeholder = { Text("192.168.1.50", fontSize = 11.sp, color = MithaqTokens.MutedText) },
                                        leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(18.dp)) },
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                        singleLine = true,
                                        textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MithaqTokens.PrimaryBlue,
                                            unfocusedBorderColor = Color(0xFFCBD5E1),
                                            focusedContainerColor = Color(0xFFFFFFFF).copy(alpha = 0.40f),
                                            unfocusedContainerColor = Color(0xFFFFFFFF).copy(alpha = 0.25f)
                                        )
                                    )

                                    Spacer(Modifier.height(8.dp))

                                    OutlinedTextField(
                                        value = tokenInput,
                                        onValueChange = { tokenInput = it },
                                        label = { Text("كلمة المرور (Token)", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.VpnKey, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(18.dp)) },
                                        trailingIcon = {
                                            IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.size(24.dp)) {
                                                Icon(if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null, tint = MithaqTokens.SecondaryText, modifier = Modifier.size(18.dp))
                                            }
                                        },
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                        singleLine = true,
                                        textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = MithaqTokens.PrimaryBlue,
                                            unfocusedBorderColor = Color(0xFFCBD5E1),
                                            focusedContainerColor = Color(0xFFFFFFFF).copy(alpha = 0.40f),
                                            unfocusedContainerColor = Color(0xFFFFFFFF).copy(alpha = 0.25f)
                                        )
                                    )

                                    Spacer(Modifier.height(10.dp))

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    startService()
                                                    showSettingsDialog = false
                                                }
                                            },
                                            enabled = !monitoring && hostInput.isNotBlank() && tokenInput.isNotBlank(),
                                            modifier = Modifier.weight(1f).height(40.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = MithaqTokens.White)
                                            Spacer(Modifier.width(4.dp))
                                            Text("بدء المراقبة", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MithaqTokens.White)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                stopServiceManually()
                                            },
                                            enabled = monitoring,
                                            modifier = Modifier.weight(1f).height(40.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MithaqTokens.Error),
                                            border = BorderStroke(MithaqTokens.BorderWidthThin, MithaqTokens.Error)
                                        ) {
                                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("إيقاف المراقبة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // SECTION 2: AUTO-BUZZER, LOGS & ALARM SOUND CONFIG
                            Text(
                                "🔔 إعدادات خيارات الصوت والسجل التلقائي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MithaqTokens.PrimaryBlue
                            )

                            // Auto-Buzzer Switch Card
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                customBorderColor = MithaqTokens.Success.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("الزمور التلقائي عند الحركة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MithaqTokens.PrimaryText)
                                        Text(if (autoBuzzerState) "يعمل تلقائياً ويسكت مع إيقاف الإنذار" else "يدوي فقط", fontSize = 10.sp, color = MithaqTokens.SecondaryText)
                                    }
                                    Switch(
                                        checked = autoBuzzerState,
                                        onCheckedChange = { enabled ->
                                            autoBuzzerState = enabled
                                            devicePrefs.edit { putBoolean("auto_buzzer", enabled) }
                                            if (enabled) onCommand("AUTO_BUZZER_ON") else onCommand("AUTO_BUZZER_OFF")
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = MithaqTokens.White, checkedTrackColor = MithaqTokens.Success)
                                    )
                                }
                            }

                            // Show Live Activity Logs Switch Card
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("عرض السجل المباشر للأحداث", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MithaqTokens.PrimaryText)
                                        Text(if (showLogsState) "إظهار سجل الأحداث بالواجهة الرئيسية" else "إخفاء سجل الأحداث بالواجهة الرئيسية", fontSize = 10.sp, color = MithaqTokens.SecondaryText)
                                    }
                                    Switch(
                                        checked = showLogsState,
                                        onCheckedChange = { enabled ->
                                            showLogsState = enabled
                                            devicePrefs.edit { putBoolean("show_activity_logs", enabled) }
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = MithaqTokens.White, checkedTrackColor = MithaqTokens.Success)
                                    )
                                }
                            }

                            // Sound Selector
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("نغمة التنبيه على الهاتف", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MithaqTokens.PrimaryText)
                                    Spacer(Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                updateAlarmSoundSetting("DEFAULT", null, null)
                                                Toast.makeText(context, "✅ تم حفظ النغمة الافتراضية بنجاح", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (currentSoundType == "DEFAULT") MithaqTokens.PrimaryBlue else Color(0xFFE2E8F0).copy(alpha = 0.6f))
                                        ) {
                                            Text("الافتراضي", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "DEFAULT") MithaqTokens.White else MithaqTokens.PrimaryText)
                                        }

                                        Button(
                                            onClick = {
                                                updateAlarmSoundSetting("POLICE", null, null)
                                                Toast.makeText(context, "✅ تم حفظ نغمة صفارة الشرطة بنجاح", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (currentSoundType == "POLICE") MithaqTokens.PrimaryBlue else Color(0xFFE2E8F0).copy(alpha = 0.6f))
                                        ) {
                                            Text("صفارة شرطة", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "POLICE") MithaqTokens.White else MithaqTokens.PrimaryText)
                                        }

                                        Button(
                                            onClick = { audioPicker.launch("audio/*") },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (currentSoundType == "CUSTOM") MithaqTokens.PrimaryBlue else Color(0xFFE2E8F0).copy(alpha = 0.6f))
                                        ) {
                                            Text("ملف صوتي", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "CUSTOM") MithaqTokens.White else MithaqTokens.PrimaryText)
                                        }
                                    }

                                    if (currentSoundType == "CUSTOM") {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "الملف المحدد: $customSoundName",
                                            fontSize = 10.sp,
                                            color = MithaqTokens.SecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // SECTION 3: BACKGROUND OPERATION SETTINGS
                            Text(
                                "🛡️ إعدادات الصلاحيات والتشغيل المستمر بالخلفية",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MithaqTokens.PrimaryBlue
                            )

                            PermissionStatusRow(
                                title = "1. الإشعارات والتنبيهات 🔔",
                                description = "ضروري لعرض حالة المراقبة والتنبيهات الفورية؛ قد يطلب النظام السماح.",
                                isGranted = hasNotification,
                                icon = Icons.Default.NotificationsActive,
                                iconColor = MithaqTokens.PrimaryBlue,
                                onGrant = {
                                    if (Build.VERSION.SDK_INT >= 33 &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                        )
                                    }
                                }
                            )

                            if (Build.VERSION.SDK_INT >= 34) {
                                PermissionStatusRow(
                                    title = "2. إنذار ملء الشاشة 🚨",
                                    description = "لفتح شاشة إنذار السرقة ملء الشاشة عند قفل الهاتف.",
                                    isGranted = hasFullScreenIntent,
                                    icon = Icons.Default.Warning,
                                    iconColor = MithaqTokens.Error,
                                    onGrant = {
                                        try {
                                            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                                data = "package:${context.packageName}".toUri()
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {}
                                    }
                                )
                            }

                            PermissionStatusRow(
                                title = "3. التشغيل التلقائي (خاصة Redmi / Xiaomi / Samsung / Honor) 🔄",
                                description = "مهم جداً: تفعيل «التشغيل التلقائي» يمنع النظام من إيقاف الخدمة ويسمح بالعمل المستمر بعد إغلاق التطبيق أو إعادة تشغيل الهاتف.",
                                isGranted = false,
                                statusLabel = "ضبط يدوي",
                                icon = Icons.Default.PlayArrow,
                                iconColor = MithaqTokens.PrimaryBlue,
                                onGrant = {
                                    if (AutoStartHelper.isXiaomiDevice()) {
                                        if (!AutoStartHelper.openXiaomiAutostartSettings(context)) {
                                            AutoStartHelper.openAutoStartSettings(context)
                                        }
                                    } else {
                                        if (!AutoStartHelper.openAutoStartSettings(context)) {
                                            Toast.makeText(
                                                context,
                                                "تعذر فتح إعدادات التشغيل بالخلفية تلقائياً، يرجى فتحها من إعدادات الهاتف.",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                }
                            )

                            if (AutoStartHelper.isXiaomiDevice()) {
                                PermissionStatusRow(
                                    title = "4. موفر البطارية Xiaomi (اختر: بدون قيود) ⚡",
                                    description = "خاص بأجهزة Redmi / Xiaomi / POCO: يجب الدخول على موفر البطارية واختيار «بدون قيود» حتى لا تُقتل المراقبة عند إغلاق الشاشة.",
                                    isGranted = false,
                                    statusLabel = "ضبط يدوي",
                                    icon = Icons.Default.BatteryChargingFull,
                                    iconColor = MithaqTokens.Warning,
                                    onGrant = {
                                        if (!AutoStartHelper.openXiaomiBatterySaverSettings(context)) {
                                            Toast.makeText(
                                                context,
                                                "افتح إعدادات التطبيق -> البطارية والأداء -> موفر البطارية -> اختر (بدون قيود)",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                )
                            }

                            PermissionStatusRow(
                                title = if (AutoStartHelper.isXiaomiDevice()) "5. استثناء توفير البطارية (Doze Mode) 🔋" else "4. استثناء توفير البطارية (Doze Mode) 🔋",
                                description = "استثناء التطبيق من نظام توفير الطاقة حتى لا يُجمد اتصال الـ Socket في الخمول.",
                                isGranted = isIgnoringBattery,
                                icon = Icons.Default.BatteryChargingFull,
                                iconColor = MithaqTokens.Warning,
                                onGrant = {
                                    try {
                                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                            data = "package:${context.packageName}".toUri()
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                }
                            )

                            PermissionStatusRow(
                                title = if (AutoStartHelper.isXiaomiDevice()) "6. الظهور فوق التطبيقات والنوافذ 🪟" else "5. الظهور فوق التطبيقات 🪟",
                                description = "يسمح بإظهار شاشة الإنذار والنوافذ المنبثقة فوق التطبيقات والألعاب.",
                                isGranted = hasOverlay,
                                icon = Icons.Default.SystemUpdate,
                                iconColor = MithaqTokens.AmbientPurple,
                                onGrant = {
                                    try {
                                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                                            data = "package:${context.packageName}".toUri()
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {}
                                }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showSettingsDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                    ) {
                        Text("حفظ التغيرات وإغلاق", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Add Device Dialog
        if (showAddDeviceDialog) {
            var newName by remember { mutableStateOf("") }
            var newHost by remember { mutableStateOf("") }
            var newToken by remember { mutableStateOf("") }
            var newSensorType by remember { mutableStateOf(SensorType.MOTION_THERMAL) }
            var newPasswordVisible by remember { mutableStateOf(false) }
            var addScanMessage by remember { mutableStateOf("") }
            var addScanFound by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { showAddDeviceDialog = false },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
                shape = RoundedCornerShape(28.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MithaqTokens.PrimaryBlue.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("إضافة جهاز جديد", color = MithaqTokens.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("ربط جهاز ESP32 واختيار نوع الحساس", color = MithaqTokens.SecondaryText, fontSize = 10.sp)
                            }
                        }
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            OutlinedTextField(
                                value = newName,
                                onValueChange = { newName = it },
                                label = { Text("اسم الجهاز (مثال: المستودع)", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp),
                                shape = RoundedCornerShape(14.dp)
                            )

                            // SENSOR TYPE SELECTION
                            Text(
                                "نوع الحساس المربوط بالمنظومة:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MithaqTokens.PrimaryText
                            )

                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    SensorType.MOTION_THERMAL to Pair("👁️ حساس حركة حراري (PIR HC-SR501)", "مطابق للصورة: لكشف حركة الأشخاص والأجسام"),
                                    SensorType.VIBRATION to Pair("⚡ حساس اهتزاز وصدمات (SW-420)", "لكشف الضربات والاهتزازات على الجسم المحمي"),
                                    SensorType.DUAL_MOTION_VIBRATION to Pair("🛡️ نظام أمني مزدوج (حركة + اهتزاز)", "تكامل تام ومتزامن بين الحساسين لأقصى درجات الحماية")
                                ).forEach { (type, info) ->
                                    val isSelected = newSensorType == type
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isSelected) MithaqTokens.PrimaryBlue.copy(alpha = 0.10f)
                                                else Color.White
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) MithaqTokens.PrimaryBlue else Color(0xFFE2E8F0),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { newSensorType = type }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    2.dp,
                                                    if (isSelected) MithaqTokens.PrimaryBlue else MithaqTokens.MutedText,
                                                    CircleShape
                                                )
                                                .background(
                                                    if (isSelected) MithaqTokens.PrimaryBlue else Color.Transparent
                                                )
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                info.first,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) MithaqTokens.PrimaryBlue else MithaqTokens.PrimaryText
                                            )
                                            Text(
                                                info.second,
                                                fontSize = 10.sp,
                                                color = MithaqTokens.SecondaryText
                                            )
                                        }
                                    }
                                }
                            }

                            // View Wiring Guide Button inside Add Dialog
                            OutlinedButton(
                                onClick = {
                                    activeWiringGuideSensorType = newSensorType
                                    showWiringGuideDialog = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MithaqTokens.PrimaryBlue),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("عرض دليل التوصيل الإلكتروني والكود 🛠️", fontSize = 11.sp, color = MithaqTokens.PrimaryBlue, fontWeight = FontWeight.Bold)
                            }

                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.35f),
                                elevation = 0.dp
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("اكتشاف عنوان الجهاز", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MithaqTokens.PrimaryText)
                                        FilledTonalButton(
                                            onClick = {
                                                addScanMessage = "جاري البحث في الشبكة..."
                                                addScanFound = false
                                                coroutineScope.launch {
                                                    val foundIp = scanForEsp32()
                                                    if (foundIp != null) {
                                                        newHost = foundIp
                                                        addScanFound = true
                                                        addScanMessage = scanStatusMessage
                                                    } else {
                                                        addScanFound = false
                                                        addScanMessage = scanStatusMessage
                                                    }
                                                }
                                            },
                                            enabled = !isScanning,
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                            colors = ButtonDefaults.filledTonalButtonColors(containerColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.14f))
                                        ) {
                                            if (isScanning) {
                                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = MithaqTokens.PrimaryBlue)
                                                Spacer(Modifier.width(6.dp))
                                                Text("جاري البحث", fontSize = 10.sp, color = MithaqTokens.PrimaryText)
                                            } else {
                                                Icon(Icons.Default.Search, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text("بحث تلقائي", fontSize = 10.sp, color = MithaqTokens.PrimaryText)
                                            }
                                        }
                                    }

                                    if (addScanMessage.isNotBlank()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background((if (addScanFound) MithaqTokens.Success else MithaqTokens.Warning).copy(alpha = 0.10f))
                                                .padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(if (addScanFound) MithaqTokens.Success else MithaqTokens.Warning)
                                            )
                                            Spacer(Modifier.width(7.dp))
                                            Text(
                                                addScanMessage,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (addScanFound) MithaqTokens.Success else MithaqTokens.SecondaryText,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = newHost,
                                onValueChange = { newHost = it },
                                label = { Text("عنوان IP", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                isError = newHost.isNotBlank() && !isValidEspHost(newHost),
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp),
                                shape = RoundedCornerShape(14.dp)
                            )
                            if (newHost.isNotBlank() && !isValidEspHost(newHost)) {
                                Text(
                                    "أدخل عنوان IP صحيحًا مثل 192.168.1.50",
                                    color = MithaqTokens.Error,
                                    fontSize = 10.sp
                                )
                            }
                            OutlinedTextField(
                                value = newToken,
                                onValueChange = { newToken = it },
                                label = { Text("كلمة المرور (Token)", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Default.VpnKey, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    IconButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                                        Icon(
                                            if (newPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = null,
                                            tint = MithaqTokens.SecondaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (newPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newName.isNotBlank() && isValidEspHost(newHost) && newToken.isNotBlank()) {
                                val newDev = EspDevice(
                                    name = newName.trim(),
                                    host = newHost.trim(),
                                    token = newToken.trim(),
                                    sensorType = newSensorType
                                )
                                val updated = devices + newDev
                                if (persistDeviceList(updated)) {
                                    showAddDeviceDialog = false
                                    activateDevice(newDev)
                                    addLog("تم إضافة الجهاز: ${newDev.name}", LogType.SUCCESS)
                                }
                            }
                        },
                        enabled = newName.isNotBlank() && isValidEspHost(newHost) && newToken.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                    ) {
                        Text("حفظ وإضافة", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDeviceDialog = false }) {
                        Text("إلغاء", color = MithaqTokens.SecondaryText)
                    }
                }
            )
        }

        // Quick Device Options Dialog (on Long Press or More Click)
        selectedDeviceForActions?.let { dev ->
            AlertDialog(
                onDismissRequest = { selectedDeviceForActions = null },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
                shape = RoundedCornerShape(24.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MithaqTokens.PrimaryBlue.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Memory,
                                    contentDescription = null,
                                    tint = MithaqTokens.PrimaryBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    dev.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MithaqTokens.PrimaryText
                                )
                                Text(
                                    dev.host,
                                    fontSize = 11.sp,
                                    color = MithaqTokens.SecondaryText
                                )
                            }
                        }
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Action 1: Edit
                            Surface(
                                onClick = {
                                    val target = dev
                                    selectedDeviceForActions = null
                                    editingDevice = target
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MithaqTokens.PrimaryBlue.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, MithaqTokens.PrimaryBlue.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = null,
                                        tint = MithaqTokens.PrimaryBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "تعديل بيانات الجهاز",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MithaqTokens.PrimaryBlue
                                    )
                                }
                            }

                            // Action 2: Wiring Guide
                            Surface(
                                onClick = {
                                    val target = dev
                                    selectedDeviceForActions = null
                                    activeWiringGuideSensorType = target.sensorType
                                    showWiringGuideDialog = true
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MithaqTokens.PrimaryBlue.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, MithaqTokens.PrimaryBlue.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MithaqTokens.PrimaryBlue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "طريقة التوصيل والدبابيس",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MithaqTokens.PrimaryBlue
                                    )
                                }
                            }

                            // Action 3: Delete
                            Surface(
                                onClick = {
                                    val target = dev
                                    selectedDeviceForActions = null
                                    devicePendingDeletion = target
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MithaqTokens.Error.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, MithaqTokens.Error.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MithaqTokens.Error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "حذف الجهاز",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = MithaqTokens.Error
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedDeviceForActions = null }) {
                        Text("إغلاق", fontWeight = FontWeight.Bold, color = MithaqTokens.SecondaryText)
                    }
                }
            )
        }

        // Edit / Delete Device Dialog
        editingDevice?.let { dev ->
            var editName by remember { mutableStateOf(dev.name) }
            var editHost by remember { mutableStateOf(dev.host) }
            var editToken by remember { mutableStateOf(dev.token) }
            var editSensorType by remember(dev.id) { mutableStateOf(dev.sensorType) }
            var editPasswordVisible by remember(dev.id) { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { editingDevice = null },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
                shape = RoundedCornerShape(28.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text("تعديل أو حذف الجهاز", color = MithaqTokens.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(MithaqTokens.SpacingS)
                        ) {
                            OutlinedTextField(
                                value = editName,
                                onValueChange = { editName = it },
                                label = { Text("اسم الجهاز", fontSize = 11.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp)
                            )
                            OutlinedTextField(
                                value = editHost,
                                onValueChange = { editHost = it },
                                label = { Text("عنوان IP", fontSize = 11.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                isError = editHost.isNotBlank() && !isValidEspHost(editHost),
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp)
                            )
                            if (editHost.isNotBlank() && !isValidEspHost(editHost)) {
                                Text("عنوان IP أو اسم المضيف غير صالح.", color = MithaqTokens.Error, fontSize = 10.sp)
                            }
                            OutlinedTextField(
                                value = editToken,
                                onValueChange = { editToken = it },
                                label = { Text("كلمة المرور (Token)", fontSize = 11.sp) },
                                trailingIcon = {
                                    IconButton(onClick = { editPasswordVisible = !editPasswordVisible }) {
                                        Icon(
                                            if (editPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                            contentDescription = null,
                                            tint = MithaqTokens.SecondaryText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                visualTransformation = if (editPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp)
                            )

                            // SENSOR TYPE SELECTION
                            Text(
                                "نوع الحساس المربوط بالمنظومة:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MithaqTokens.PrimaryText
                            )

                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    SensorType.MOTION_THERMAL to Pair("👁️ حساس حركة حراري (PIR HC-SR501)", "مطابق للصورة: لكشف حركة الأشخاص والأجسام"),
                                    SensorType.VIBRATION to Pair("⚡ حساس اهتزاز وصدمات (SW-420)", "لكشف الضربات والاهتزازات على الجسم المحمي"),
                                    SensorType.DUAL_MOTION_VIBRATION to Pair("🛡️ نظام أمني مزدوج (حركة + اهتزاز)", "تكامل تام ومتزامن بين الحساسين لأقصى درجات الحماية")
                                ).forEach { (type, info) ->
                                    val isSelected = editSensorType == type
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (isSelected) MithaqTokens.PrimaryBlue.copy(alpha = 0.10f)
                                                else Color.White
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) MithaqTokens.PrimaryBlue else Color(0xFFE2E8F0),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { editSensorType = type }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    2.dp,
                                                    if (isSelected) MithaqTokens.PrimaryBlue else MithaqTokens.MutedText,
                                                    CircleShape
                                                )
                                                .background(
                                                    if (isSelected) MithaqTokens.PrimaryBlue else Color.Transparent
                                                )
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                info.first,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) MithaqTokens.PrimaryBlue else MithaqTokens.PrimaryText
                                            )
                                            Text(
                                                info.second,
                                                fontSize = 10.sp,
                                                color = MithaqTokens.SecondaryText
                                            )
                                        }
                                    }
                                }
                            }

                            // View Wiring Guide Button inside Edit Dialog
                            OutlinedButton(
                                onClick = {
                                    activeWiringGuideSensorType = editSensorType
                                    showWiringGuideDialog = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MithaqTokens.PrimaryBlue),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("عرض دليل التوصيل الإلكتروني والكود 🛠️", fontSize = 11.sp, color = MithaqTokens.PrimaryBlue, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val updatedDevice = dev.copy(
                                name = editName.trim(),
                                host = editHost.trim(),
                                token = editToken.trim(),
                                sensorType = editSensorType
                            )
                            val updatedList = devices.map {
                                if (it.id == dev.id) updatedDevice else it
                            }
                            if (persistDeviceList(updatedList)) {
                                if (selectedDevice?.id == dev.id) {
                                    selectedDevice = updatedDevice
                                    hostInput = updatedDevice.host
                                    tokenInput = updatedDevice.token
                                    persistActiveCredentials(updatedDevice.host, updatedDevice.token)
                                    if (monitoring) {
                                        isConnected = false
                                        isAuthenticated = false
                                        serviceStatePrefs.edit {
                                            putBoolean("is_connected", false)
                                            putBoolean("is_authenticated", false)
                                        }
                                        onStart(updatedDevice.host, updatedDevice.token)
                                    }
                                }
                                editingDevice = null
                                addLog("تم تحديث بيانات ${updatedDevice.name}", LogType.SUCCESS)
                            }
                        },
                        enabled = editName.isNotBlank() && isValidEspHost(editHost) && editToken.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                    ) {
                        Text("حفظ التعديلات", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                devicePendingDeletion = dev
                                editingDevice = null
                            }
                        ) {
                            Text("حذف الجهاز", color = MithaqTokens.Error)
                        }
                        TextButton(onClick = { editingDevice = null }) {
                            Text("إلغاء", color = MithaqTokens.SecondaryText)
                        }
                    }
                }
            )
        }

        devicePendingDeletion?.let { device ->
            AlertDialog(
                onDismissRequest = { devicePendingDeletion = null },
                containerColor = Color(0xFFF8FAFC),
                shape = RoundedCornerShape(24.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text("حذف الجهاز؟", color = MithaqTokens.PrimaryText, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            "سيتم حذف «${device.name}» من القائمة. إذا كان الاتصال به نشطًا فسيتم التبديل إلى جهاز آخر.",
                            color = MithaqTokens.SecondaryText
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { deleteDevice(device) },
                        colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.Error),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("حذف الجهاز", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { devicePendingDeletion = null }) {
                        Text("إلغاء", color = MithaqTokens.SecondaryText)
                    }
                }
            )
        }

        // Wi-Fi Guide Dialog (4 Steps)
        if (showGuideDialog) {
            AlertDialog(
                onDismissRequest = { showGuideDialog = false },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier.fillMaxWidth().widthIn(max = 500.dp),
                shape = RoundedCornerShape(28.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(MithaqTokens.SpacingS))
                            Text("دليل ربط ESP32 بالواي فاي لأول مرة", color = MithaqTokens.PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(MithaqTokens.SpacingS),
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            GuideStepItem(
                                step = "1",
                                text = "عند تشغيل الـ ESP32 لأول مرة (أو إذا لم يجد شبكة محفوظة)، سيبث شبكة واي فاي خاصة به اسمها ....."
                            )
                            GuideStepItem(
                                step = "2",
                                text = "تتصل بهاتفك بهذه الشبكة (كلمة المرور: Ahmadabad)، وتفتح المتصفح على العنوان 192.168.4.1."
                            )
                            GuideStepItem(
                                step = "3",
                                text = "ستظهر لك صفحة ويب بسيطة تدخل من خلالها اسم شبكة منزلك (SSID) وكلمة المرور (Password) وكلمة مرور التطبيق (Token)."
                            )
                            GuideStepItem(
                                step = "4",
                                text = "يحفظ الـ ESP32 هذه البيانات في الذاكرة الداخلية ويعيد تشغيل نفسه ليتصل بشبكة منزلك تلقائياً للأبد!"
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showGuideDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                    ) {
                        Text("فهمت، شكراً", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Sensor Wiring & Code Guide Dialog
        if (showWiringGuideDialog) {
            SensorWiringGuideDialog(
                initialSensorType = activeWiringGuideSensorType ?: SensorType.MOTION_THERMAL,
                onDismiss = { showWiringGuideDialog = false }
            )
        }

        // Flashing Emergency Warning Overlay
        AnimatedVisibility(
            visible = showEmergencyAlert,
            modifier = Modifier.fillMaxSize()
        ) {
            val infiniteTransition = rememberInfiniteTransition(label = "emergencyFlashing")
            val flashingColor by infiniteTransition.animateColor(
                initialValue = MithaqTokens.Error,
                targetValue = Color(0xFF991B1B),
                animationSpec = infiniteRepeatable(
                    animation = tween(350, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "flashingColor"
            )
            val iconScale by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.20f,
                animationSpec = infiniteRepeatable(
                    animation = tween(350, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "iconScale"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(flashingColor)
                    .padding(MithaqTokens.SpacingXL),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(110.dp)
                            .scale(iconScale)
                            .clip(CircleShape)
                            .background(MithaqTokens.White.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(MithaqTokens.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MithaqTokens.Error,
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    Text(
                        text = "🚨 تنبيه أمني خطير جداً! 🚨",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MithaqTokens.White,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(MithaqTokens.SpacingM))

                    Text(
                        text = "تم رصد حركة باقتحام في المكان المراقب الآن!\nتم إطلاق صفارة الإنذار بصوت مرتفع مع اهتزاز قوي.",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MithaqTokens.White.copy(alpha = 0.9f),
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )

                    Spacer(Modifier.height(40.dp))

                    Button(
                        onClick = {
                            onCommand("SILENCE")
                            context.getSharedPreferences("service_state", Context.MODE_PRIVATE)
                                .edit()
                                .putBoolean("motion_alert_active", false)
                                .apply()
                            showEmergencyAlert = false
                            addLog("تم إسكات الإنذار وإغلاق التحذير", LogType.SUCCESS)
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(54.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MithaqTokens.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = MithaqTokens.ElevationMedium)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = MithaqTokens.Error,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(MithaqTokens.SpacingS))
                        Text(
                            text = "إسكات الإنذار وإغلاق التحذير",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MithaqTokens.Error
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HeaderBrand(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(end = if (compact) 2.dp else 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 34.dp else 38.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(MithaqTokens.PrimaryBlue, MithaqTokens.SecondaryBlue)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Security,
                contentDescription = null,
                tint = MithaqTokens.White,
                modifier = Modifier.size(if (compact) 18.dp else 20.dp)
            )
        }
        Spacer(Modifier.width(if (compact) 7.dp else 10.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                "نظام الحماية الذكي",
                fontSize = if (compact) 12.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                color = MithaqTokens.PrimaryText,
                maxLines = 1
            )
            if (!compact) {
                Text(
                    "ESP32 SECURITY HUB",
                    fontSize = 8.sp,
                    color = MithaqTokens.PrimaryBlue,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun PermissionStatusRow(
    title: String,
    description: String,
    isGranted: Boolean,
    statusLabel: String? = null,
    icon: ImageVector,
    iconColor: Color,
    onGrant: () -> Unit
) {
    LiquidGlassCard(
        onClick = onGrant,
        shape = RoundedCornerShape(18.dp),
        customBorderColor = if (isGranted) MithaqTokens.Success else MithaqTokens.Error,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(iconColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MithaqTokens.PrimaryText
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isGranted) MithaqTokens.Success.copy(alpha = 0.15f) else MithaqTokens.Error.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = statusLabel ?: if (isGranted) "مفعلة ✅" else "منح الإذن ⚡",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGranted) MithaqTokens.Success else MithaqTokens.Error,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = description,
                fontSize = 10.sp,
                color = MithaqTokens.SecondaryText,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
fun GuideStepItem(step: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(MithaqTokens.PrimaryBlue),
            contentAlignment = Alignment.Center
        ) {
            Text(step, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MithaqTokens.White)
        }
        Spacer(Modifier.width(MithaqTokens.SpacingS))
        Text(
            text = text,
            fontSize = 12.sp,
            color = MithaqTokens.PrimaryText,
            modifier = Modifier.weight(1f),
            lineHeight = 17.sp
        )
    }
}

@Composable
fun HeroStatusCard(
    monitoring: Boolean,
    serviceStatus: String,
    statusColor: Color
) {
    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        customBorderColor = statusColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (monitoring) "حالة الاتصال والخدمة" else "المراقبة متوقفة",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MithaqTokens.PrimaryText
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = serviceStatus,
                    fontSize = 11.sp,
                    color = MithaqTokens.SecondaryText,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ModernGridCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
        customBorderColor = if (enabled) color else null,
        modifier = modifier.height(58.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (enabled) color.copy(alpha = 0.15f) else MithaqTokens.MutedText.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) color else MithaqTokens.SecondaryText,
                    modifier = Modifier.size(17.dp)
                )
            }

            Spacer(Modifier.width(MithaqTokens.SpacingS))

            Column {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) MithaqTokens.PrimaryText else MithaqTokens.SecondaryText
                )
                Text(
                    text = subtitle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MithaqTokens.SecondaryText
                )
            }
        }
    }
}

@Composable
fun SensorWiringGuideDialog(
    initialSensorType: SensorType,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(initialSensorType) }
    val wiringInfo = selectedTab.getWiringInfo()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFFF8FAFC).copy(alpha = 0.98f),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        shape = RoundedCornerShape(28.dp),
        title = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MithaqTokens.PrimaryBlue.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = MithaqTokens.PrimaryBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "دليل توصيل الحساسات و ESP32",
                            color = MithaqTokens.PrimaryText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "خارطة التوصيل الإلكتروني والكود البرمجي الصحيح",
                            color = MithaqTokens.SecondaryText,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // TAB SELECTOR
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFE2E8F0).copy(alpha = 0.7f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            SensorType.MOTION_THERMAL to "👁️ حركة (PIR)",
                            SensorType.VIBRATION to "⚡ اهتزاز (SW420)",
                            SensorType.DUAL_MOTION_VIBRATION to "🛡️ نظام مزدوج"
                        ).forEach { (sensorType, title) ->
                            val isSelected = selectedTab == sensorType
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MithaqTokens.PrimaryBlue else Color.Transparent
                                    )
                                    .clickable { selectedTab = sensorType }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    title,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MithaqTokens.White else MithaqTokens.PrimaryText
                                )
                            }
                        }
                    }

                    // MODEL OVERVIEW CARD
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        customBorderColor = MithaqTokens.PrimaryBlue.copy(alpha = 0.3f),
                        elevation = 0.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                wiringInfo.sensorModel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MithaqTokens.PrimaryBlue
                            )
                            Text(
                                wiringInfo.overview,
                                fontSize = 11.sp,
                                color = MithaqTokens.PrimaryText,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    // WIRING TABLE
                    Text(
                        "خارطة توصيل الأسلاك مع ESP32 (دقيقة 100%):",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MithaqTokens.PrimaryText
                    )

                    wiringInfo.pins.forEach { pin ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(Color(pin.wireHexColor))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        pin.pinLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MithaqTokens.PrimaryText
                                    )
                                    Text(
                                        pin.espPin,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MithaqTokens.PrimaryBlue
                                    )
                                }
                                Text(
                                    pin.description,
                                    fontSize = 10.sp,
                                    color = MithaqTokens.SecondaryText
                                )
                            }
                        }
                    }

                    // NOTES
                    Text(
                        "تعليمات التوصيل والضبط الفعلي:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MithaqTokens.PrimaryText
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wiringInfo.notes.forEach { note ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("•", color = MithaqTokens.PrimaryBlue, fontWeight = FontWeight.Bold)
                                Text(
                                    note,
                                    fontSize = 11.sp,
                                    color = MithaqTokens.PrimaryText,
                                    lineHeight = 15.sp,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // ESP32 CODE SNIPPET
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "كود ESP32 البرمجي (جاهز للرفع):",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MithaqTokens.PrimaryText
                        )
                        Button(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(wiringInfo.esp32CodeSnippet))
                                Toast.makeText(context, "تم نسخ كود ESP32 إلى الحافظة بنجاح!", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = MithaqTokens.White)
                            Spacer(Modifier.width(4.dp))
                            Text("نسخ الكود", fontSize = 10.sp, color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A))
                            .padding(12.dp)
                    ) {
                        Text(
                            wiringInfo.esp32CodeSnippet,
                            fontSize = 10.sp,
                            color = Color(0xFF38BDF8),
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
            ) {
                Text("إغلاق", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
            }
        }
    )
}

