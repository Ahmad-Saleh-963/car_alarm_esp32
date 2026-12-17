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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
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
import androidx.compose.ui.text.input.KeyboardType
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
            ESP32AlarmTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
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
        val intent = Intent(this, AlarmSocketService::class.java).apply {
            action = AlarmSocketService.ACTION_START
            putExtra(AlarmSocketService.EXTRA_HOST, host)
            putExtra(AlarmSocketService.EXTRA_TOKEN, token)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopMonitoring() {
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

@Composable
fun ESP32AlarmTheme(content: @Composable () -> Unit) {
    val modernDarkScheme = darkColorScheme(
        primary = Color(0xFF38BDF8),
        secondary = Color(0xFF34D399),
        tertiary = Color(0xFFFBBF24),
        background = Color(0xFF0B0F19),
        surface = Color(0xFF111827),
        surfaceVariant = Color(0xFF1F2937),
        onPrimary = Color.White,
        onBackground = Color(0xFFF9FAFB),
        onSurface = Color(0xFFF9FAFB),
        error = Color(0xFFF87171)
    )

    MaterialTheme(
        colorScheme = modernDarkScheme,
        content = content
    )
}

enum class LogType {
    INFO, SUCCESS, WARNING, ERROR, ESP_DISCOVERED
}

data class LogEntry(
    val timestamp: String,
    val message: String,
    val type: LogType = LogType.INFO
)

@SuppressLint("BatteryLife", "UseKtx")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlarmDashboard(
    onStart: (String, String) -> Unit,
    onStop: () -> Unit,
    onCommand: (String) -> Unit
) {
    val context = LocalContext.current
    val securePrefs = remember { SecurePreferences(context) }
    val prefs = remember { context.getSharedPreferences("service_state", Context.MODE_PRIVATE) }
    val settingsPrefs = remember { context.getSharedPreferences("alarm_settings", Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()

    var devices by remember { mutableStateOf(securePrefs.loadDevices()) }
    var selectedDevice by remember { mutableStateOf(devices.firstOrNull()) }

    var hostInput by remember { mutableStateOf(selectedDevice?.host ?: "") }
    var tokenInput by remember { mutableStateOf(selectedDevice?.token ?: "") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<EspDevice?>(null) }

    var currentSoundType by remember { mutableStateOf(settingsPrefs.getString("alarm_sound_type", "DEFAULT") ?: "DEFAULT") }
    var customSoundName by remember { mutableStateOf(settingsPrefs.getString("alarm_custom_name", "غير محدد") ?: "غير محدد") }
    var autoBuzzerState by remember { mutableStateOf(settingsPrefs.getBoolean("auto_buzzer", true)) }

    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}

            settingsPrefs.edit {
                putString("alarm_sound_type", "CUSTOM")
                    .putString("alarm_custom_uri", uri.toString())
                    .putString("alarm_custom_name", uri.lastPathSegment ?: "ملف صوتي مخصص")
            }

            currentSoundType = "CUSTOM"
            customSoundName = uri.lastPathSegment ?: "ملف صوتي مخصص"
        }
    }

    var monitoring by remember { mutableStateOf(prefs.getBoolean("is_monitoring", false)) }
    var isConnected by remember { mutableStateOf(prefs.getBoolean("is_connected", false)) }
    var isAuthenticated by remember { mutableStateOf(prefs.getBoolean("is_authenticated", false)) }
    var serviceStatus by remember { mutableStateOf(prefs.getString("status", "المراقبة غير مفعلة") ?: "المراقبة غير مفعلة") }
    var activityLogs by remember { mutableStateOf(listOf<LogEntry>()) }
    var showEmergencyAlert by remember { mutableStateOf(prefs.getBoolean("motion_alert_active", false)) }

    fun addLog(message: String, type: LogType = LogType.INFO) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        activityLogs = (listOf(LogEntry(timestamp, message, type)) + activityLogs).take(5)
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
            val currentStatus = prefs.getString("status", "جاري الاتصال...") ?: "جاري الاتصال..."
            val isRunning = prefs.getBoolean("is_monitoring", false)
            val connected = prefs.getBoolean("is_connected", false)
            val auth = prefs.getBoolean("is_authenticated", false)
            val motionActive = prefs.getBoolean("motion_alert_active", false)

            if (monitoring != isRunning) monitoring = isRunning
            if (isConnected != connected) isConnected = connected
            if (isAuthenticated != auth) isAuthenticated = auth
            if (showEmergencyAlert != motionActive) showEmergencyAlert = motionActive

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

    // Ultra Fast & 100% Guaranteed Parallel Subnet & UDP Discovery Scanner
    suspend fun scanForEsp32() {
        isScanning = true
        addLog("جاري البحث الفائق التوازي عن ESP32...", LogType.INFO)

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

            // 2. Parallel Fast Coroutine Subnet Scan across all 254 IPs (0ms - 1200ms max)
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
            hostInput = foundIp
            addLog("🎯 تم اكتشاف ESP32 تلقائياً: $foundIp", LogType.ESP_DISCOVERED)
        } else {
            addLog("⚠️ لم يتم العثور تلقائياً، أدخل IP يدوياً.", LogType.WARNING)
        }
    }

    fun startService() {
        if (hostInput.isBlank() || tokenInput.isBlank()) return
        onStart(hostInput.trim(), tokenInput)
        monitoring = true
        addLog("بدء المراقبة للـ ESP32: $hostInput", LogType.INFO)
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startService()
    }

    val statusColor by animateColorAsState(
        targetValue = when {
            !monitoring -> Color(0xFF64748B)
            isAuthenticated -> Color(0xFF34D399) // Connected & Authenticated (Emerald)
            isConnected -> Color(0xFF38BDF8)     // Connected (Cyan)
            serviceStatus.contains("حركة") -> Color(0xFFF87171)
            else -> Color(0xFFFBBF24)
        },
        label = "statusColor"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header with Fleet Buttons & 24/7 Autostart Permissions Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            "نظام الحماية الذكي",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            "REAL-TIME ESP32 HUB",
                            fontSize = 8.sp,
                            color = Color(0xFF94A3B8),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    // 24/7 Permanent Autostart & Execution Guarantee Button
                    Button(
                        onClick = { showPermissionsDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7F1D1D))
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFFFCA5A5))
                        Spacer(Modifier.width(2.dp))
                        Text("الضمان 24/7", fontSize = 10.sp, color = Color.White)
                    }

                    Button(
                        onClick = { showGuideDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFF38BDF8))
                        Spacer(Modifier.width(2.dp))
                        Text("الواي فاي", fontSize = 10.sp, color = Color.White)
                    }

                    Button(
                        onClick = { showAddDeviceDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(32.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2937))
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(13.dp), tint = Color(0xFF38BDF8))
                        Spacer(Modifier.width(2.dp))
                        Text("إضافة", fontSize = 10.sp, color = Color.White)
                    }
                }
            }

            // Fleet Devices Horizontal Selector Strip
            if (devices.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(devices) { dev ->
                        val isSelected = selectedDevice?.id == dev.id
                        Surface(
                            modifier = Modifier
                                .height(44.dp)
                                .combinedClickable(
                                    onClick = {
                                        selectedDevice = dev
                                        hostInput = dev.host
                                        tokenInput = dev.token
                                    },
                                    onLongClick = {
                                        editingDevice = dev
                                    }
                                ),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color(0xFF38BDF8).copy(alpha = 0.2f) else Color(0xFF111827),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFF38BDF8) else Color(0xFF1F2937)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected && isAuthenticated) Color(0xFF34D399) else Color(
                                            0xFF64748B
                                        )
                                        )
                                )
                                Spacer(Modifier.width(6.dp))
                                Column {
                                    Text(
                                        dev.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color.White else Color(0xFF94A3B8)
                                    )
                                    Text(
                                        dev.host,
                                        fontSize = 9.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Hero Status Card (Real-Time Zero Latency Status)
            HeroStatusCard(
                monitoring = monitoring,
                serviceStatus = serviceStatus,
                statusColor = statusColor
            )

            Spacer(Modifier.height(6.dp))

            // Alarm Sound Selection & Custom Tone Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1F2937))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("نغمة الإنذار والزمور", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                        }
                        Text(
                            text = when (currentSoundType) {
                                "DEFAULT" -> "الافتراضي"
                                "POLICE" -> "صفارة شرطة"
                                "CUSTOM" -> "مخصص"
                                else -> "الافتراضي"
                            },
                            fontSize = 10.sp,
                            color = Color(0xFF34D399),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                settingsPrefs.edit {putString("alarm_sound_type", "DEFAULT")}
                                currentSoundType = "DEFAULT"
                                addLog("تم اختيار نغمة الإنذار الافتراضية", LogType.SUCCESS)
                            },
                            modifier = Modifier.weight(1f).height(34.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (currentSoundType == "DEFAULT") Color(0xFF38BDF8) else Color(0xFF1F2937)
                            )
                        ) {
                            Text("الافتراضي", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "DEFAULT") Color.Black else Color.White)
                        }

                        Button(
                            onClick = {
                                settingsPrefs.edit {putString("alarm_sound_type", "POLICE")}
                                currentSoundType = "POLICE"
                                addLog("تم اختيار صفارة الشرطة", LogType.SUCCESS)
                            },
                            modifier = Modifier.weight(1f).height(34.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (currentSoundType == "POLICE") Color(0xFF38BDF8) else Color(0xFF1F2937)
                            )
                        ) {
                            Text("صفارة شرطة", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "POLICE") Color.Black else Color.White)
                        }

                        Button(
                            onClick = {
                                audioPicker.launch("audio/*")
                            },
                            modifier = Modifier.weight(1f).height(34.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (currentSoundType == "CUSTOM") Color(0xFF38BDF8) else Color(0xFF1F2937)
                            )
                        ) {
                            Text("ملف صوتي", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (currentSoundType == "CUSTOM") Color.Black else Color.White)
                        }
                    }

                    if (currentSoundType == "CUSTOM") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "الملف: $customSoundName (مع حماية ضد الحذف التلقائي)",
                            fontSize = 9.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Auto Buzzer on Motion Toggle Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1F2937))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF38BDF8).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "الزمور التلقائي عند الحركة",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White
                            )
                            Text(
                                if (autoBuzzerState) "يعمل تلقائياً عند الحركة ويسكت مع إيقاف الإنذار" else "يدوي فقط (معطل تلقائياً)",
                                fontSize = 9.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    Switch(
                        checked = autoBuzzerState,
                        onCheckedChange = { enabled ->
                            autoBuzzerState = enabled
                            settingsPrefs.edit { putBoolean("auto_buzzer", enabled) }
                            if (enabled) {
                                onCommand("AUTO_BUZZER_ON")
                                addLog("تم تفعيل الزمور التلقائي عند الحركة", LogType.SUCCESS)
                            } else {
                                onCommand("AUTO_BUZZER_OFF")
                                addLog("تم تعطيل الزمور التلقائي (يدوي فقط)", LogType.WARNING)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF34D399),
                            uncheckedThumbColor = Color.Gray,
                            uncheckedTrackColor = Color(0xFF374151)
                        )
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Real-Time Control Grid (Arm / Disarm)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModernGridCard(
                    title = "تفعيل الحماية",
                    subtitle = "ARM",
                    icon = Icons.Default.Shield,
                    color = Color(0xFF34D399),
                    enabled = monitoring && isAuthenticated,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCommand("ARM")
                        addLog("تفعيل الحماية (ARM)", LogType.SUCCESS)
                    }
                )

                ModernGridCard(
                    title = "تعطيل الحماية",
                    subtitle = "DISARM",
                    icon = Icons.Default.LockOpen,
                    color = Color(0xFFFBBF24),
                    enabled = monitoring && isAuthenticated,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCommand("DISARM")
                        addLog("تعطيل الحماية (DISARM)", LogType.WARNING)
                    }
                )
            }

            Spacer(Modifier.height(6.dp))

            // Real-Time Control Grid (Silence / Status)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ModernGridCard(
                    title = "إسكات الزمور",
                    subtitle = "SILENCE",
                    icon = Icons.AutoMirrored.Filled.VolumeOff,
                    color = Color(0xFFF87171),
                    enabled = monitoring && isAuthenticated,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCommand("SILENCE")
                        addLog("إسكات الزمور", LogType.WARNING)
                    }
                )

                ModernGridCard(
                    title = "تحديث الحالة",
                    subtitle = "STATUS",
                    icon = Icons.Default.Refresh,
                    color = Color(0xFF38BDF8),
                    enabled = monitoring && isAuthenticated,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onCommand("STATUS")
                        addLog("تحديث الحالة", LogType.INFO)
                    }
                )
            }

            Spacer(Modifier.height(6.dp))

            // Manual Buzzer Control Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2937)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF374151))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFF87171).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "الزمور اليدوي (Pin 21)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = Color.White
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = {
                                onCommand("BUZZER_ON")
                                addLog("تشغيل الزمور يدوياً", LogType.ERROR)
                            },
                            enabled = monitoring && isAuthenticated,
                            modifier = Modifier.height(34.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF87171))
                        ) {
                            Text("تشغيل", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                onCommand("BUZZER_OFF")
                                addLog("إيقاف الزمور اليدوي", LogType.SUCCESS)
                            },
                            enabled = monitoring && isAuthenticated,
                            modifier = Modifier.height(34.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF34D399)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34D399))
                        ) {
                            Text("إيقاف", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Connection Settings Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Router,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "إعدادات الجهاز الحالي",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Color.White
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                coroutineScope.launch {
                                    scanForEsp32()
                                }
                            },
                            enabled = !isScanning && !monitoring,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(10.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("جاري...", fontSize = 10.sp)
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("بحث تلقائي", fontSize = 10.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("عنوان IP", fontSize = 11.sp) },
                        placeholder = { Text("192.168.1.50", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        leadingIcon = {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledTextColor = Color.Gray,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF374151),
                            focusedLabelColor = Color(0xFF38BDF8),
                            unfocusedLabelColor = Color(0xFF94A3B8),
                            cursorColor = Color(0xFF38BDF8),
                            focusedContainerColor = Color(0xFF0B0F19),
                            unfocusedContainerColor = Color(0xFF0B0F19)
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                    )

                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("كلمة المرور", fontSize = 11.sp) },
                        placeholder = { Text("أدخل كلمة المرور", fontSize = 11.sp, color = Color(0xFF64748B)) },
                        leadingIcon = {
                            Icon(Icons.Default.VpnKey, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }, modifier = Modifier.size(24.dp)) {
                                Icon(
                                    if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = null,
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledTextColor = Color.Gray,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF374151),
                            focusedLabelColor = Color(0xFF38BDF8),
                            unfocusedLabelColor = Color(0xFF94A3B8),
                            cursorColor = Color(0xFF38BDF8),
                            focusedContainerColor = Color(0xFF0B0F19),
                            unfocusedContainerColor = Color(0xFF0B0F19)
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    startService()
                                }
                            },
                            enabled = !monitoring && hostInput.isNotBlank() && tokenInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("بدء المراقبة", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                        }

                        OutlinedButton(
                            onClick = {
                                onStop()
                                monitoring = false
                                addLog("تم إيقاف المراقبة", LogType.WARNING)
                            },
                            enabled = monitoring,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF87171))
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("إيقاف", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Activity Logs
            if (activityLogs.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1F2937))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF38BDF8))
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "السجل المباشر للأحداث",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color.White
                                )
                            }
                            TextButton(
                                onClick = { activityLogs = emptyList() },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.height(20.dp)
                            ) {
                                Text("مسح", fontSize = 9.sp, color = Color(0xFF94A3B8))
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        activityLogs.forEach { entry ->
                            val dotColor = when (entry.type) {
                                LogType.ESP_DISCOVERED -> Color(0xFFC084FC)
                                LogType.SUCCESS -> Color(0xFF34D399)
                                LogType.WARNING -> Color(0xFFFBBF24)
                                LogType.ERROR -> Color(0xFFF87171)
                                LogType.INFO -> Color(0xFF38BDF8)
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = entry.timestamp,
                                    fontSize = 9.sp,
                                    color = Color(0xFF64748B),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = entry.message,
                                    fontSize = 10.sp,
                                    color = when (entry.type) {
                                        LogType.ESP_DISCOVERED -> Color(0xFFE879F9)
                                        LogType.SUCCESS -> Color(0xFF34D399)
                                        LogType.ERROR -> Color(0xFFF87171)
                                        else -> Color(0xFFE5E7EB)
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

            Spacer(Modifier.height(4.dp))
            Text("Real-Time Multi-ESP32 Hub v3.0", color = Color(0xFF475569), fontSize = 8.sp)
            Spacer(Modifier.height(4.dp))
        }

        // Centralized 24/7 Permanent Autostart & Execution Guarantee Permissions Dialog
        if (showPermissionsDialog) {
            var isAutoStartConfigured by remember { mutableStateOf(settingsPrefs.getBoolean("autostart_configured", false)) }
            val hasOverlay = Settings.canDrawOverlays(context)
            val hasAutoStart = AutoStartHelper.isAutoStartSupported()
            val hasNotification = if (Build.VERSION.SDK_INT >= 33) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true

            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val hasExactAlarm = if (Build.VERSION.SDK_INT >= 31) {
                alarmManager.canScheduleExactAlarms()
            } else true

            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val isIgnoringBattery = powerManager.isIgnoringBatteryOptimizations(context.packageName)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val hasFullScreenIntent = if (Build.VERSION.SDK_INT >= 34) {
                notificationManager.canUseFullScreenIntent()
            } else true

            AlertDialog(
                onDismissRequest = { showPermissionsDialog = false },
                containerColor = Color(0xFF1E293B),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("مركز إدارة الصلاحيات 24/7", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("تحديث حالة الأذونات لحظياً والعمل الدائم", color = Color(0xFF94A3B8), fontSize = 10.sp)
                        }
                    }
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        // 1. Notification Permission
                        PermissionStatusRow(
                            title = "1. الإشعارات والتنبيهات 🔔",
                            description = "ضرورية لتلقي التنبيهات الأمنية الفورية عند كشف حركة.",
                            isGranted = hasNotification,
                            icon = Icons.Default.NotificationsActive,
                            iconColor = Color(0xFF38BDF8),
                            onGrant = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )

                        // 2. Exact Alarms & Reminders Permission (Android 12+)
                        if (Build.VERSION.SDK_INT >= 31) {
                            PermissionStatusRow(
                                title = "2. ضبط المنبهات والتذكيرات الدقيقة ⏰",
                                description = "مطلوبة لإبقاء خدمة المراقبة دقيقة وتلقائية بالكامل.",
                                isGranted = hasExactAlarm,
                                icon = Icons.Default.AccessAlarm,
                                iconColor = Color(0xFF34D399),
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

                        // 3. Full Screen Alarm Intent Permission (Android 14+)
                        if (Build.VERSION.SDK_INT >= 34) {
                            PermissionStatusRow(
                                title = "3. إنذار ملء الشاشة 🚨",
                                description = "يسمح بإطلاق الشاشة الحمراء فوراً حتى عند قفل الموبايل.",
                                isGranted = hasFullScreenIntent,
                                icon = Icons.Default.Warning,
                                iconColor = Color(0xFFF87171),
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

                        // 4. OEM Auto-Start Manager
                        if (hasAutoStart) {
                            PermissionStatusRow(
                                title = "4. التشغيل التلقائي (Auto-Start) 🔄",
                                description = "منع هواتف (Xiaomi, Huawei, Oppo, Samsung) من قفل التطبيق بالخلفية.",
                                isGranted = isAutoStartConfigured,
                                icon = Icons.Default.PlayArrow,
                                iconColor = Color(0xFF38BDF8),
                                onGrant = {
                                    settingsPrefs.edit { putBoolean("autostart_configured", true) }
                                    isAutoStartConfigured = true
                                    AutoStartHelper.openAutoStartSettings(context)
                                    addLog("تم فتح إعدادات التشغيل التلقائي", LogType.SUCCESS)
                                }
                            )
                        }

                        // 5. Ignore Battery Optimizations
                        PermissionStatusRow(
                            title = "5. استثناء توفير البطارية 🔋",
                            description = "يضمن استمرار الخدمة 24/7 دون أن يوقفها موفر الطاقة.",
                            isGranted = isIgnoringBattery,
                            icon = Icons.Default.BatteryChargingFull,
                            iconColor = Color(0xFFFBBF24),
                            onGrant = {
                                try {
                                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = "package:${context.packageName}".toUri()
                                    }
                                    context.startActivity(intent)
                                } catch (_: Exception) {}
                            }
                        )

                        // 6. Display Over Other Apps (Overlay)
                        PermissionStatusRow(
                            title = "6. الظهور فوق التطبيقات 🪟",
                            description = "يسمح بفتح نافذة التحذير فوق أي تطبيق آخر مفعل.",
                            isGranted = hasOverlay,
                            icon = Icons.Default.SystemUpdate,
                            iconColor = Color(0xFFA855F7),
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
                },
                confirmButton = {
                    Button(
                        onClick = { showPermissionsDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                    ) {
                        Text("إغلاق والعودة", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Add Device Dialog
        if (showAddDeviceDialog) {
            var newName by remember { mutableStateOf("") }
            var newHost by remember { mutableStateOf(hostInput) }
            var newToken by remember { mutableStateOf(tokenInput) }

            AlertDialog(
                onDismissRequest = { showAddDeviceDialog = false },
                containerColor = Color(0xFF1E293B),
                title = { Text("إضافة جهاز ESP32 جديد", color = Color.White, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("اسم الجهاز (مثال: المستودع)", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                        )
                        OutlinedTextField(
                            value = newHost,
                            onValueChange = { newHost = it },
                            label = { Text("عنوان IP", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                        )
                        OutlinedTextField(
                            value = newToken,
                            onValueChange = { newToken = it },
                            label = { Text("كلمة المرور (Token)", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                        )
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                    ) {
                        Text("حفظ وإضافة", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddDeviceDialog = false }) {
                        Text("إلغاء", color = Color(0xFF94A3B8))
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
                containerColor = Color(0xFF1E293B),
                title = { Text("تعديل أو حذف الجهاز", color = Color.White, fontSize = 16.sp) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            label = { Text("اسم الجهاز", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                        )
                        OutlinedTextField(
                            value = editHost,
                            onValueChange = { editHost = it },
                            label = { Text("عنوان IP", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                        )
                        OutlinedTextField(
                            value = editToken,
                            onValueChange = { editToken = it },
                            label = { Text("كلمة المرور (Token)", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp)
                        )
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                    ) {
                        Text("حفظ التعديلات", color = Color.Black, fontWeight = FontWeight.Bold)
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
                            Text("حذف الجهاز", color = Color(0xFFF87171))
                        }
                        TextButton(onClick = { editingDevice = null }) {
                            Text("إلغاء", color = Color(0xFF94A3B8))
                        }
                    }
                }
            )
        }

        // Wi-Fi Guide Dialog (4 Steps)
        if (showGuideDialog) {
            AlertDialog(
                onDismissRequest = { showGuideDialog = false },
                containerColor = Color(0xFF1E293B),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Wifi, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("دليل ربط ESP32 بالواي فاي لأول مرة", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                },
                confirmButton = {
                    Button(
                        onClick = { showGuideDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                    ) {
                        Text("فهمت، شكراً", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // Flashing Terrifying Red Emergency Warning Overlay
        AnimatedVisibility(
            visible = showEmergencyAlert,
            modifier = Modifier.fillMaxSize()
        ) {
            val infiniteTransition = rememberInfiniteTransition(label = "emergencyFlashing")
            val flashingColor by infiniteTransition.animateColor(
                initialValue = Color(0xFFDC2626), // Bright Red
                targetValue = Color(0xFF450A0A),  // Deep Crimson Red
                animationSpec = infiniteRepeatable(
                    animation = tween(350, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "flashingColor"
            )
            val iconScale by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.25f,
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
                    .padding(20.dp),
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
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))

                    Text(
                        text = "🚨 تنبيه أمني خطير جداً! 🚨",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "تم رصد حركة باقتحام في المكان المراقب الآن!\nتم إطلاق صفارة الإنذار بصوت مرتفع مع اهتزاز قوي.",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFFECACA),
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
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            tint = Color(0xFF7F1D1D),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "إسكات الإنذار وإغلاق التحذير",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7F1D1D)
                        )
                    }
                }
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
    Card(
        onClick = onGrant,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isGranted) Color(0xFF059669).copy(alpha = 0.5f) else Color(0xFFB91C1C).copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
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
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(iconColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isGranted) Color(0xFF064E3B) else Color(0xFF7F1D1D)
                ) {
                    Text(
                        text = if (isGranted) "مفعلة ✅" else "منح الإذن ⚡",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGranted) Color(0xFF34D399) else Color(0xFFFCA5A5),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = description,
                fontSize = 10.sp,
                color = Color(0xFF94A3B8),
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
                .background(Color(0xFF38BDF8)),
            contentAlignment = Alignment.Center
        ) {
            Text(step, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 12.sp,
            color = Color(0xFFE2E8F0),
            modifier = Modifier.weight(1f),
            lineHeight = 17.sp
        )
    }
}

fun getLocalSubnet(): String? {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        for (intf in interfaces) {
            val addrs = intf.inetAddresses
            for (addr in addrs) {
                if (!addr.isLoopbackAddress && addr is java.net.Inet4Address) {
                    val hostAddress = addr.hostAddress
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
    } catch (e: Exception) {}
    return null
}

@Composable
fun HeroStatusCard(
    monitoring: Boolean,
    serviceStatus: String,
    statusColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1F2937)),
        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (monitoring) "حالة الاتصال والخدمة" else "المراقبة متوقفة",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = serviceStatus,
                    fontSize = 10.sp,
                    color = Color(0xFF94A3B8),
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
    Card(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1F2937),
            disabledContainerColor = Color(0xFF1F2937).copy(alpha = 0.4f)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (enabled) color.copy(alpha = 0.3f) else Color(0xFF374151)
        ),
        modifier = modifier.height(52.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (enabled) color.copy(alpha = 0.15f) else Color(0xFF374151)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) color else Color(0xFF6B7280),
                    modifier = Modifier.size(14.dp)
                )
            }

            Spacer(Modifier.width(6.dp))

            Column {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) Color.White else Color(0xFF6B7280)
                )
                Text(
                    text = subtitle,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF6B7280)
                )
            }
        }
    }
}
