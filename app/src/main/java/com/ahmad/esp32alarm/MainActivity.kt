package com.ahmad.esp32alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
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
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.LockOpen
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import com.ahmad.esp32alarm.model.EspDevice
import com.ahmad.esp32alarm.service.AlarmSocketService
import com.ahmad.esp32alarm.storage.SecurePreferences
import com.ahmad.esp32alarm.ui.components.LiquidGlassBackgroundMesh
import com.ahmad.esp32alarm.ui.components.LiquidGlassCard
import com.ahmad.esp32alarm.ui.theme.MithaqLiquidGlassTheme
import com.ahmad.esp32alarm.ui.theme.MithaqTokens
import com.ahmad.esp32alarm.utils.AutoStartHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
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

    private fun startMonitoring(host: String, token: String) {
        getSharedPreferences("service_state", MODE_PRIVATE).edit {
            putBoolean("is_monitoring", true)
        }
        val intent = Intent(this, AlarmSocketService::class.java).apply {
            action = AlarmSocketService.ACTION_START
            putExtra(AlarmSocketService.EXTRA_HOST, host)
            putExtra(AlarmSocketService.EXTRA_TOKEN, token)
        }
        ContextCompat.startForegroundService(this, intent)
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

    var devices by remember {
        mutableStateOf(
            securePrefs.loadDevices().let { loaded ->
                loaded.ifEmpty {
                    val defaultDev =
                        EspDevice(name = "جهاز رئيسي", host = "192.168.1.50", token = "ahmadsaleh")
                    securePrefs.saveDevices(listOf(defaultDev))
                    listOf(defaultDev)
                }
            }
        )
    }
    var selectedDevice by remember { mutableStateOf(devices.firstOrNull()) }

    // PER-DEVICE PREFERENCES SCOPING
    val deviceKey = selectedDevice?.id ?: "default_device"
    val devicePrefs = remember(deviceKey) { context.getSharedPreferences("settings_$deviceKey", Context.MODE_PRIVATE) }

    var hostInput by remember { mutableStateOf(selectedDevice?.host ?: "192.168.1.50") }
    var tokenInput by remember { mutableStateOf(selectedDevice?.token ?: "ahmadsaleh") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var scanStatusMessage by remember { mutableStateOf("") }
    var scanFoundIp by remember { mutableStateOf(false) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<EspDevice?>(null) }

    var currentSoundType by remember { mutableStateOf(devicePrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT") }
    var customSoundName by remember { mutableStateOf(devicePrefs.getString("alarm_custom_name", "غير محدد") ?: "غير محدد") }
    var autoBuzzerState by remember { mutableStateOf(devicePrefs.getBoolean("auto_buzzer", true)) }
    var showLogsState by remember { mutableStateOf(devicePrefs.getBoolean("show_activity_logs", true)) }

    // Synchronize UI when switching devices
    LaunchedEffect(deviceKey) {
        currentSoundType = devicePrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT"
        customSoundName = devicePrefs.getString("alarm_custom_name", "غير محدد") ?: "غير محدد"
        autoBuzzerState = devicePrefs.getBoolean("auto_buzzer", true)
        showLogsState = devicePrefs.getBoolean("show_activity_logs", true)
        selectedDevice?.let {
            hostInput = it.host
            tokenInput = it.token
        }
    }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}

            devicePrefs.edit {
                putString("alarm_sound_type", "CUSTOM")
                    .putString("alarm_custom_uri", uri.toString())
                    .putString("alarm_custom_name", uri.lastPathSegment ?: "ملف صوتي مخصص")
            }

            currentSoundType = "CUSTOM"
            customSoundName = uri.lastPathSegment ?: "ملف صوتي مخصص"
        }
    }

    var monitoring by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_monitoring", false)) }
    var isConnected by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_connected", false)) }
    var isAuthenticated by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_authenticated", false)) }
    var serviceStatus by remember { mutableStateOf(serviceStatePrefs.getString("status", "المراقبة متوقفة") ?: "المراقبة متوقفة") }
    var activityLogs by remember { mutableStateOf(listOf<LogEntry>()) }
    var showEmergencyAlert by remember { mutableStateOf(serviceStatePrefs.getBoolean("motion_alert_active", false)) }
    var isArmed by remember { mutableStateOf(serviceStatePrefs.getBoolean("is_armed", false)) }

    fun addLog(message: String, type: LogType = LogType.INFO) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        activityLogs = (listOf(LogEntry(timestamp, message, type)) + activityLogs).take(5)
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
            delay(50.milliseconds)
        }
    }

    // Ultra Fast & 100% Guaranteed Parallel Subnet & UDP Discovery Channel
    suspend fun scanForEsp32(): String? {
        isScanning = true
        scanStatusMessage = "جاري البحث في الشبكة..."
        scanFoundIp = false
        addLog("جاري البحث عن الحساس...", LogType.INFO)

        val foundIp = withContext(Dispatchers.IO) {
            var discoveredIp: String? = null

            // 1. Send UDP probe & Listen on port 4210
            try {
                val udpSocket = DatagramSocket(4210).apply {
                    soTimeout = 400
                    broadcast = true
                }
                val probeMsg = "DISCOVER_ESP32_ALARM".toByteArray()
                val broadcastAddr = java.net.InetAddress.getByName("255.255.255.255")
                val probePacket = DatagramPacket(probeMsg, probeMsg.size, broadcastAddr, 4210)
                udpSocket.send(probePacket)

                val buffer = ByteArray(256)
                val packet = DatagramPacket(buffer, buffer.size)
                udpSocket.receive(packet)
                val message = String(packet.data, 0, packet.length)
                if (message.contains("ESP32_ALARM_DISCOVERY")) {
                    discoveredIp = packet.address.hostAddress
                }
                udpSocket.close()
            } catch (_: Exception) {}

            if (discoveredIp != null) return@withContext discoveredIp

            // 2. Parallel Fast Coroutine Subnet Scan across all 254 IPs
            val subnet = getLocalSubnet() ?: "192.168.1"
            val jobs = (1..254).map { i ->
                async(Dispatchers.IO) {
                    try {
                        val socket = Socket()
                        socket.connect(InetSocketAddress("$subnet.$i", 81), 180)
                        socket.close()
                        "$subnet.$i"
                    } catch (_: Exception) {
                        null
                    }
                }
            }

            val results = jobs.awaitAll().filterNotNull()
            results.firstOrNull()
        }

        isScanning = false
        if (foundIp != null) {
            scanFoundIp = true
            scanStatusMessage = "تم العثور على الجهاز: $foundIp"
            addLog("🎯 تم اكتشاف ESP32 تلقائياً: $foundIp", LogType.ESP_DISCOVERED)
        } else {
            scanStatusMessage = "لم يتم العثور على الجهاز، يمكنك إدخال IP يدويًا"
            addLog("⚠️ لم يتم العثور تلقائياً، أدخل IP يدوياً.", LogType.WARNING)
        }
        return foundIp
    }

    fun startService() {
        if (hostInput.isBlank() || tokenInput.isBlank()) return
        devicePrefs.edit { putBoolean("is_monitoring", true) }
        serviceStatePrefs.edit { putBoolean("is_monitoring", true) }
        onStart(hostInput.trim(), tokenInput.trim())
        monitoring = true
        addLog("بدء المراقبة للـ ESP32: $hostInput", LogType.INFO)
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

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startService()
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
                    val compactHeader = maxWidth < 360.dp
                    if (compactHeader) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                HeaderBrand(modifier = Modifier.weight(1f), compact = true)
                                Spacer(Modifier.width(6.dp))
                                Row(
                                    modifier = Modifier.width(78.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    IconButton(
                                        onClick = { showSettingsDialog = true },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MithaqTokens.PrimaryBlue)
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = MithaqTokens.White, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { showAddDeviceDialog = true },
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE2E8F0).copy(alpha = 0.95f))
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "إضافة جهاز", tint = MithaqTokens.PrimaryBlue, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HeaderBrand()
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showSettingsDialog = true },
                                    shape = RoundedCornerShape(MithaqTokens.CornerRadiusPill),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(36.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(15.dp), tint = MithaqTokens.White)
                                    Spacer(Modifier.width(4.dp))
                                    Text("الإعدادات", fontSize = 12.sp, color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showAddDeviceDialog = true },
                                    shape = RoundedCornerShape(MithaqTokens.CornerRadiusPill),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(36.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2E8F0).copy(alpha = 0.85f))
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = MithaqTokens.PrimaryBlue)
                                    Spacer(Modifier.width(3.dp))
                                    Text("إضافة", fontSize = 12.sp, color = MithaqTokens.PrimaryText, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Fleet Devices Selector Strip
            if (devices.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(devices) { dev ->
                        val isSelected = selectedDevice?.id == dev.id
                        LiquidGlassCard(
                            onClick = {
                                selectedDevice = dev
                                hostInput = dev.host
                                tokenInput = dev.token
                            },
                            shape = RoundedCornerShape(16.dp),
                            customBorderColor = if (isSelected) MithaqTokens.PrimaryBlue else null,
                            elevation = if (isSelected) MithaqTokens.ElevationLow else 0.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected && isAuthenticated) MithaqTokens.Success else MithaqTokens.MutedText)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        dev.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) MithaqTokens.PrimaryText else MithaqTokens.SecondaryText
                                    )
                                    Text(
                                        dev.host,
                                        fontSize = 10.sp,
                                        color = MithaqTokens.SecondaryText
                                    )
                                }
                            }
                        }
                    }
                }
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

            // Manual Buzzer Control Card (Pin 21 Instant Trigger)
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                customBorderColor = MithaqTokens.Error.copy(alpha = 0.6f),
                shape = RoundedCornerShape(20.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val compactBuzzer = maxWidth < 380.dp
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(if (compactBuzzer) 12.dp else 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (compactBuzzer) 36.dp else 40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MithaqTokens.Error.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = MithaqTokens.Error,
                                    modifier = Modifier.size(if (compactBuzzer) 18.dp else 20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "الزمور اليدوي المباشر",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compactBuzzer) 13.sp else 14.sp,
                                    color = MithaqTokens.PrimaryText
                                )
                                Text(
                                    "اختبار الزمور على Pin 21",
                                    fontSize = 9.sp,
                                    color = MithaqTokens.SecondaryText
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onCommand("BUZZER_ON")
                                    addLog("تشغيل الزمور يدوياً", LogType.ERROR)
                                },
                                enabled = monitoring && isAuthenticated,
                                modifier = Modifier.weight(1f).height(40.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.Error)
                            ) {
                                Text("تشغيل", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MithaqTokens.White)
                            }
                            OutlinedButton(
                                onClick = {
                                    onCommand("BUZZER_OFF")
                                    addLog("إيقاف الزمور اليدوي", LogType.SUCCESS)
                                },
                                enabled = monitoring && isAuthenticated,
                                modifier = Modifier.weight(1f).height(40.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MithaqTokens.Success),
                                border = BorderStroke(MithaqTokens.BorderWidthThin, MithaqTokens.Success)
                            ) {
                                Text("إيقاف", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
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
            var isAutoStartConfigured by remember { mutableStateOf(devicePrefs.getBoolean("autostart_configured", false)) }
            val hasOverlay = Settings.canDrawOverlays(context)
            val hasAutoStart = AutoStartHelper.isAutoStartSupported()
            val hasNotification =
                Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val hasExactAlarm = Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val isIgnoringBattery = powerManager.isIgnoringBatteryOptimizations(context.packageName)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
                                    Text("نغمة الإنذار والزمور المختارة", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MithaqTokens.PrimaryText)
                                    Spacer(Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                devicePrefs.edit { putString("alarm_sound_type", "DEFAULT") }
                                                currentSoundType = "DEFAULT"
                                            },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = if (currentSoundType == "DEFAULT") MithaqTokens.PrimaryBlue else Color(0xFFE2E8F0).copy(alpha = 0.6f))
                                        ) {
                                            Text("الافتراضي", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "DEFAULT") MithaqTokens.White else MithaqTokens.PrimaryText)
                                        }

                                        Button(
                                            onClick = {
                                                devicePrefs.edit { putString("alarm_sound_type", "POLICE") }
                                                currentSoundType = "POLICE"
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
                                }
                            }

                            // SECTION 3: 24/7 PERMISSIONS MANAGEMENT
                            Text(
                                "🛡️ إدارة الصلاحيات وضمان التشغيل 24/7",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MithaqTokens.PrimaryBlue
                            )

                            PermissionStatusRow(
                                title = "1. الإشعارات والتنبيهات 🔔",
                                description = "ضرورية لتلقي التنبيهات الأمنية الفورية عند كشف حركة.",
                                isGranted = hasNotification,
                                icon = Icons.Default.NotificationsActive,
                                iconColor = MithaqTokens.PrimaryBlue,
                                onGrant = {
                                    if (Build.VERSION.SDK_INT >= 33) {
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )

                            if (Build.VERSION.SDK_INT >= 31) {
                                PermissionStatusRow(
                                    title = "2. ضبط المنبهات والتذكيرات الدقيقة ⏰",
                                    description = "مطلوبة لإبقاء خدمة المراقبة دقيقة وتلقائية بالكامل.",
                                    isGranted = hasExactAlarm,
                                    icon = Icons.Default.AccessAlarm,
                                    iconColor = MithaqTokens.Success,
                                    onGrant = {
                                        try {
                                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                data = "package:${context.packageName}".toUri()
                                            }
                                            context.startActivity(intent)
                                        } catch (_: Exception) {}
                                    }
                                )
                            }

                            if (Build.VERSION.SDK_INT >= 34) {
                                PermissionStatusRow(
                                    title = "3. إنذار ملء الشاشة 🚨",
                                    description = "يسمح بإطلاق الشاشة الحمراء فوراً حتى عند قفل الموبايل.",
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

                            if (hasAutoStart) {
                                PermissionStatusRow(
                                    title = "4. التشغيل التلقائي (Auto-Start) 🔄",
                                    description = "منع هواتف (Xiaomi, Huawei, Oppo, Samsung) من قفل التطبيق بالخلفية.",
                                    isGranted = isAutoStartConfigured,
                                    icon = Icons.Default.PlayArrow,
                                    iconColor = MithaqTokens.PrimaryBlue,
                                    onGrant = {
                                        devicePrefs.edit { putBoolean("autostart_configured", true) }
                                        isAutoStartConfigured = true
                                        AutoStartHelper.openAutoStartSettings(context)
                                    }
                                )
                            }

                            PermissionStatusRow(
                                title = "5. استثناء توفير البطارية 🔋",
                                description = "يضمن استمرار الخدمة 24/7 دون أن يوقفها موفر الطاقة.",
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
                                title = "6. الظهور فوق التطبيقات 🪟",
                                description = "يسمح بفتح نافذة التحذير فوق أي تطبيق آخر مفعل.",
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
            var newPasswordVisible by remember { mutableStateOf(false) }
            var addScanMessage by remember { mutableStateOf("") }
            var addScanFound by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { showAddDeviceDialog = false },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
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
                                Text("ربط جهاز ESP32 بجهازك", color = MithaqTokens.SecondaryText, fontSize = 10.sp)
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
                                                        addScanMessage = "تم العثور على الجهاز: $foundIp"
                                                    } else {
                                                        addScanFound = false
                                                        addScanMessage = "لم يتم العثور على الجهاز؛ أدخل عنوان IP يدويًا"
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
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp),
                                shape = RoundedCornerShape(14.dp)
                            )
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
                            if (newName.isNotBlank() && newHost.isNotBlank() && newToken.isNotBlank()) {
                                val newDev = EspDevice(name = newName.trim(), host = newHost.trim(), token = newToken.trim())
                                val updated = devices + newDev
                                securePrefs.saveDevices(updated)
                                devices = updated
                                selectedDevice = newDev
                                hostInput = newDev.host
                                tokenInput = newDev.token
                                showAddDeviceDialog = false
                                addLog("تم إضافة الجهاز: ${newDev.name}", LogType.SUCCESS)
                            }
                        },
                        enabled = newName.isNotBlank() && newHost.isNotBlank() && newToken.isNotBlank(),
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

        // Edit / Delete Device Dialog
        editingDevice?.let { dev ->
            var editName by remember { mutableStateOf(dev.name) }
            var editHost by remember { mutableStateOf(dev.host) }
            var editToken by remember { mutableStateOf(dev.token) }

            AlertDialog(
                onDismissRequest = { editingDevice = null },
                containerColor = Color(0xFFF8FAFC).copy(alpha = 0.95f),
                modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp),
                shape = RoundedCornerShape(28.dp),
                title = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text("تعديل أو حذف الجهاز", color = MithaqTokens.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(verticalArrangement = Arrangement.spacedBy(MithaqTokens.SpacingS)) {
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
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp)
                            )
                            OutlinedTextField(
                                value = editToken,
                                onValueChange = { editToken = it },
                                label = { Text("كلمة المرور (Token)", fontSize = 11.sp) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                textStyle = TextStyle(color = MithaqTokens.PrimaryText, fontSize = 14.sp)
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val updatedList = devices.map { if (it.id == dev.id) it.copy(name = editName, host = editHost, token = editToken) else it }
                            securePrefs.saveDevices(updatedList)
                            devices = updatedList
                            if (selectedDevice?.id == dev.id) {
                                selectedDevice = updatedList.firstOrNull { it.id == dev.id }
                                hostInput = editHost
                                tokenInput = editToken
                            }
                            editingDevice = null
                            addLog("تم تحديث بيانات الجهاز", LogType.SUCCESS)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MithaqTokens.PrimaryBlue)
                    ) {
                        Text("حفظ التعديلات", color = MithaqTokens.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                val updatedList = devices.filter { it.id != dev.id }
                                securePrefs.saveDevices(updatedList)
                                devices = updatedList
                                if (selectedDevice?.id == dev.id) {
                                    selectedDevice = updatedList.firstOrNull()
                                    hostInput = selectedDevice?.host ?: ""
                                    tokenInput = selectedDevice?.token ?: ""
                                }
                                editingDevice = null
                                addLog("تم حذف الجهاز", LogType.WARNING)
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
                                text = "تتصل بهاتفك بهذه الشبكة (كلمة المرور: ahmadsaleh)، وتفتح المتصفح على العنوان 192.168.4.1."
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
                        text = if (isGranted) "مفعلة ✅" else "منح الإذن ⚡",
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

fun getLocalSubnet(): String? {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        for (into in interfaces) {
            val addrs = into.inetAddresses
            for (adder in addrs) {
                if (!adder.isLoopbackAddress && adder is java.net.Inet4Address) {
                    val hostAddress = adder.hostAddress
                    val parts = hostAddress?.split(".")
                    if (parts != null && parts.size == 4) {
                        val subnet = "${parts[0]}.${parts[1]}.${parts[2]}"
                        if (subnet.startsWith("192.168.") || subnet.startsWith("10.") || subnet.startsWith("172.")) {
                            return subnet
                        }
                    }
                }
            }
        }
    } catch (_: Exception) {}
    return null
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
