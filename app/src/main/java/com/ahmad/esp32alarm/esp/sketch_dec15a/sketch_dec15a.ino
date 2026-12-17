
#include <WiFi.h>
#include <WebServer.h>
#include <WebSocketsServer.h>
#include <Preferences.h>
#include <WiFiUdp.h>

// ============================================
// HARDWARE
// ============================================

#define PIR_PIN 27
#define BUZZER_PIN 21 // GPIO 21 for Buzzer
#define STATUS_LED_PIN 2 // Built-in LED on ESP32 (GPIO 2)
#define RESET_BUTTON_PIN 0 // Built-in BOOT button on ESP32 (GPIO 0)

// ============================================
// SERVERS & STORAGE
// ============================================

WebServer server(80);
WebSocketsServer webSocket(81);
Preferences prefs;
WiFiUDP udp;

const uint16_t UDP_PORT = 4210;

String wifiSsid = "";
String wifiPass = "";
String deviceToken = "ahmadsaleh";

// ============================================
// SYSTEM STATE
// ============================================

bool armed = true;
bool motionActive = false;
bool alarmTriggered = false;
bool buzzerMuted = false;
bool manualBuzzerActive = false;
bool autoBuzzerEnabled = true;
bool pending = false;

String bootId;
String pendingEvent;

uint32_t sequenceNumber = 0;
uint32_t pendingSequence = 0;

unsigned long lastRetry = 0;
unsigned long lastSensorCheck = 0;
unsigned long lastLedCheck = 0;
unsigned long lastUdpBroadcast = 0;

const unsigned long RETRY_INTERVAL = 3000;
const unsigned long SENSOR_INTERVAL = 50;

const uint8_t MAX_CLIENTS = 8;
bool clientAuthenticated[MAX_CLIENTS] = {false};

// ============================================
// WIFI STATUS LED CONTROL (GPIO 2)
// ============================================

void updateWifiStatusLed() {
  if (WiFi.status() == WL_CONNECTED) {
    digitalWrite(STATUS_LED_PIN, HIGH); // Solid ON when Wi-Fi connected!
  } else {
    digitalWrite(STATUS_LED_PIN, LOW);  // OFF when Wi-Fi disconnected!
  }
}

// ============================================
// GUARANTEED UDP AUTO-DISCOVERY SERVER
// ============================================

void handleUdpDiscovery() {
  if (WiFi.status() != WL_CONNECTED) return;

  // Listen for incoming discovery probe from phone
  int packetSize = udp.parsePacket();
  if (packetSize) {
    char packetBuffer[255];
    int len = udp.read(packetBuffer, 255);
    if (len > 0) packetBuffer[len] = 0;

    udp.beginPacket(udp.remoteIP(), udp.remotePort());
    String reply = "ESP32_ALARM_DISCOVERY:" + WiFi.localIP().toString();
    udp.print(reply);
    udp.endPacket();
  }

  // Periodic UDP Broadcast every 2.5 seconds to 255.255.255.255
  unsigned long now = millis();
  if (now - lastUdpBroadcast >= 2500) {
    lastUdpBroadcast = now;
    udp.beginPacket(IPAddress(255, 255, 255, 255), UDP_PORT);
    String bcast = "ESP32_ALARM_DISCOVERY:" + WiFi.localIP().toString();
    udp.print(bcast);
    udp.endPacket();
  }
}

// ============================================
// BUZZER CONTROL (Active HIGH logic: HIGH = ON, LOW = OFF)
// ============================================

void updateBuzzer() {
  bool motionBuzzerActive = armed && alarmTriggered && !buzzerMuted && autoBuzzerEnabled;
  bool shouldBeOn = manualBuzzerActive || motionBuzzerActive;

  if (shouldBeOn) {
    digitalWrite(BUZZER_PIN, HIGH); // HIGH = ON for Active HIGH module
    tone(BUZZER_PIN, 2500);         // 2.5kHz tone for passive buzzers
    Serial.println("-> BUZZER PIN 21 = HIGH (BUZZER ON)");
  } else {
    noTone(BUZZER_PIN);
    digitalWrite(BUZZER_PIN, LOW); // LOW = OFF for Active HIGH module
    Serial.println("-> BUZZER PIN 21 = LOW (BUZZER OFF)");
  }
}

// ============================================
// WEBSOCKET BROADCAST
// ============================================

void sendAuthenticated(const String& message) {
  for (uint8_t i = 0; i < MAX_CLIENTS; i++) {
    if (clientAuthenticated[i]) {
      String payload = message;
      webSocket.sendTXT(i, payload);
    }
  }
}

// ============================================
// DEVICE STATUS
// ============================================

String getStatus() {
  bool motionBuzzerActive = armed && alarmTriggered && !buzzerMuted && autoBuzzerEnabled;
  String msg = "{";
  msg += "\"event\":\"status\",";
  msg += "\"armed\":" + String(armed ? "true" : "false") + ",";
  msg += "\"motion\":" + String(motionActive ? "true" : "false") + ",";
  msg += "\"buzzer\":" + String((motionBuzzerActive || manualBuzzerActive) ? "true" : "false") + ",";
  msg += "\"auto_buzzer\":" + String(autoBuzzerEnabled ? "true" : "false") + ",";
  msg += "\"ip\":\"" + WiFi.localIP().toString() + "\"}";
  return msg;
}

// ============================================
// PERSISTENT STORAGE
// ============================================

void savePending() {
  prefs.putBool("pending", pending);
  prefs.putUInt("pseq", pendingSequence);
  prefs.putString("pevent", pendingEvent);
}

void loadPending() {
  pending = prefs.getBool("pending", false);
  pendingSequence = prefs.getUInt("pseq", 0);
  pendingEvent = prefs.getString("pevent", "");
}

void createMotionEvent() {
  sequenceNumber++;
  prefs.putUInt("sequence", sequenceNumber);
  pendingSequence = sequenceNumber;

  pendingEvent =
    "{\"event\":\"motion_detected\","
    "\"motion\":true,"
    "\"buzzer\":true,"
    "\"sequence\":" + String(pendingSequence) +
    ",\"boot_id\":\"" + bootId + "\"}";

  pending = true;
  savePending();
  lastRetry = 0;
  sendAuthenticated(pendingEvent);
}

void notifyMotionEnded() {
  String message =
    "{\"event\":\"motion_ended\","
    "\"motion\":false,"
    "\"buzzer\":false}";

  sendAuthenticated(message);
  Serial.println("MOTION ENDED (Alarm status updated)");
}

void handleCommand(uint8_t client, String command) {
  if (command == "PING") {
    String pongMsg = "PONG";
    webSocket.sendTXT(client, pongMsg);
  } else if (command == "STATUS") {
    String statusMsg = getStatus();
    webSocket.sendTXT(client, statusMsg);
  } else if (command == "ARM") {
    armed = true;
    updateBuzzer();
    String resp = "{\"event\":\"armed\"}";
    webSocket.sendTXT(client, resp);
  } else if (command == "DISARM") {
    armed = false;
    alarmTriggered = false;
    buzzerMuted = false;
    manualBuzzerActive = false;
    updateBuzzer();
    String resp = "{\"event\":\"disarmed\"}";
    webSocket.sendTXT(client, resp);
  } else if (command == "SILENCE") {
    buzzerMuted = true;
    alarmTriggered = false; // Explicit silence turns off buzzer
    manualBuzzerActive = false;
    updateBuzzer();
    String resp = "{\"event\":\"buzzer_silenced\"}";
    webSocket.sendTXT(client, resp);
  } else if (command == "BUZZER_ON") {
    manualBuzzerActive = true;
    updateBuzzer();
    String resp = "{\"event\":\"buzzer_on\"}";
    webSocket.sendTXT(client, resp);
  } else if (command == "BUZZER_OFF") {
    manualBuzzerActive = false;
    updateBuzzer();
    String resp = "{\"event\":\"buzzer_off\"}";
    webSocket.sendTXT(client, resp);
  } else if (command == "AUTO_BUZZER_ON") {
    autoBuzzerEnabled = true;
    updateBuzzer();
    String resp = "{\"event\":\"auto_buzzer_on\"}";
    webSocket.sendTXT(client, resp);
    Serial.println("AUTO BUZZER ON MOTION ENABLED");
  } else if (command == "AUTO_BUZZER_OFF") {
    autoBuzzerEnabled = false;
    updateBuzzer();
    String resp = "{\"event\":\"auto_buzzer_off\"}";
    webSocket.sendTXT(client, resp);
    Serial.println("AUTO BUZZER ON MOTION DISABLED (MANUAL ONLY)");
  } else if (command.startsWith("ACK:")) {
    if (pending) {
      String expected = "ACK:" + bootId + ":" + String(pendingSequence);
      if (command == expected) {
        pending = false; pendingSequence = 0; pendingEvent = "";
        savePending();
      }
    }
  }
}

void webSocketEvent(uint8_t client, WStype_t type, uint8_t* payload, size_t length) {
  if (client >= MAX_CLIENTS) return;
  if (type == WStype_CONNECTED) {
    clientAuthenticated[client] = false;
    String connMsg = "{\"event\":\"connected\"}";
    webSocket.sendTXT(client, connMsg);
  } else if (type == WStype_DISCONNECTED) {
    clientAuthenticated[client] = false;
  } else if (type == WStype_TEXT) {
    String command = "";
    for (size_t i = 0; i < length; i++) command += (char)payload[i];

    if (command.startsWith("AUTH:")) {
      String token = command.substring(5);
      if (token == deviceToken) {
        clientAuthenticated[client] = true;
        String okMsg = "{\"event\":\"auth_ok\"}";
        webSocket.sendTXT(client, okMsg);
        String statusMsg = getStatus();
        webSocket.sendTXT(client, statusMsg);
        if (pending && pendingEvent.length() > 0) {
          String eventCopy = pendingEvent;
          webSocket.sendTXT(client, eventCopy);
        }
      } else {
        String failMsg = "{\"event\":\"auth_failed\"}";
        webSocket.sendTXT(client, failMsg);
      }
      return;
    }
    if (!clientAuthenticated[client]) return;
    handleCommand(client, command);
  }
}

// ============================================
// DYNAMIC WIFI CONFIG PORTAL (AP MODE: SSID: ....., Pass: ahmadsaleh)
// ============================================

void handleRoot() {
  String html = "<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1.0'><title>إعداد ESP32</title>";
  html += "<style>* { box-sizing: border-box; margin: 0; padding: 0; font-family: system-ui, -apple-system, sans-serif; }";
  html += "body { background: #0b0f19; color: #f8fafc; display: flex; align-items: center; justify-content: center; min-height: 100vh; padding: 20px; }";
  html += ".card { background: #111827; border: 1px solid #1f2937; border-radius: 20px; width: 100%; max-width: 380px; padding: 28px 22px; box-shadow: 0 20px 25px -5px rgba(0,0,0,0.6); text-align: center; }";
  html += ".logo { font-size: 42px; margin-bottom: 8px; }";
  html += "h2 { color: #38bdf8; font-size: 19px; font-weight: 800; margin-bottom: 4px; }";
  html += "p.sub { color: #94a3b8; font-size: 11px; font-weight: 600; letter-spacing: 0.5px; margin-bottom: 22px; }";
  html += ".form-group { text-align: right; margin-bottom: 14px; }";
  html += "label { font-size: 11px; color: #cbd5e1; font-weight: 700; display: block; margin-bottom: 5px; }";
  html += "input { width: 100%; background: #0b0f19; border: 1px solid #374151; color: #ffffff; padding: 11px 12px; border-radius: 10px; font-size: 13px; outline: none; transition: 0.2s; }";
  html += "input:focus { border-color: #38bdf8; box-shadow: 0 0 0 2px rgba(56, 189, 248, 0.25); }";
  html += ".btn { width: 100%; background: linear-gradient(135deg, #38bdf8, #0284c7); color: #000; font-size: 14px; font-weight: 800; padding: 13px; border: none; border-radius: 10px; cursor: pointer; margin-top: 8px; }";
  html += ".btn:hover { opacity: 0.92; }</style></head><body>";
  html += "<div class='card'><div class='logo'>🛡️</div><h2>إعداد شبكة ESP32</h2><p class='sub'>ESP32 SECURITY HUB SETUP</p>";
  html += "<form action='/save' method='POST'>";
  html += "<div class='form-group'><label>اسم شبكة الواي فاي (SSID)</label><input type='text' name='ssid' placeholder='أدخل اسم شبكة منزلك' required></div>";
  html += "<div class='form-group'><label>كلمة مرور الواي فاي (Password)</label><input type='password' name='pass' placeholder='أدخل كلمة مرور الواي فاي'></div>";
  html += "<div class='form-group'><label>توكن التطبيق (Token)</label><input type='text' name='token' value='ahmadsaleh' required></div>";
  html += "<button type='submit' class='btn'>حفظ وإعادة الاتصال ⚡</button>";
  html += "</form></div></body></html>";
  server.send(200, "text/html", html);
}

void handleSave() {
  String s = server.arg("ssid");
  String p = server.arg("pass");
  String t = server.arg("token");

  if (s.length() > 0) {
    prefs.putString("ssid", s);
    prefs.putString("pass", p);
    if (t.length() > 0) prefs.putString("token", t);

    String respHtml = "<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width, initial-scale=1.0'><title>تم الحفظ</title>";
    respHtml += "<style>body { background: #0b0f19; color: #34d399; font-family: system-ui, sans-serif; display: flex; align-items: center; justify-content: center; min-height: 100vh; text-align: center; padding: 20px; }";
    respHtml += ".card { background: #111827; border: 1px solid #34d399; padding: 32px 24px; border-radius: 20px; box-shadow: 0 20px 25px -5px rgba(0,0,0,0.6); max-width: 380px; width: 100%; }";
    respHtml += "h2 { margin-bottom: 8px; font-size: 20px; font-weight: bold; } p { color: #94a3b8; font-size: 13px; line-height: 1.5; }</style></head>";
    respHtml += "<body><div class='card'><h2>✅ تم حفظ بيانات الواي فاي بنجاح!</h2><p>جاري إعادة تشغيل جهاز ESP32 والاتصال بشبكتك المنزلية تلقائياً...</p></div></body></html>";

    server.send(200, "text/html", respHtml);
    delay(2500);
    ESP.restart();
  } else {
    server.send(200, "text/html", "<h3>خطأ: اسم الشبكة مطلوب!</h3><a href='/'>العودة</a>");
  }
}

void startConfigPortal() {
  WiFi.mode(WIFI_AP);
  WiFi.softAP(".....", "ahmadsaleh");

  server.on("/", handleRoot);
  server.on("/save", handleSave);
  server.begin();

  Serial.println("AP MODE STARTED: Connect to '.....' (Pass: ahmadsaleh) and open 192.168.4.1");

  // Fast blink status LED during Configuration Portal Mode
  while (true) {
    server.handleClient();
    digitalWrite(STATUS_LED_PIN, !digitalRead(STATUS_LED_PIN)); // Blink LED
    delay(250);
  }
}

// ============================================
// SETUP & LOOP
// ============================================

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);

  // Initialize Built-in Status LED (GPIO 2)
  pinMode(STATUS_LED_PIN, OUTPUT);
  digitalWrite(STATUS_LED_PIN, LOW);

  // Initialize Reset / BOOT button (GPIO 0) with internal pull-up
  pinMode(RESET_BUTTON_PIN, INPUT_PULLUP);

  prefs.begin("alarm", false);
  wifiSsid = prefs.getString("ssid", "");
  wifiPass = prefs.getString("pass", "");
  deviceToken = prefs.getString("token", "ahmadsaleh");

  bootId = prefs.getString("bootid", "");
  if (bootId.length() == 0) {
    char id[17];
    snprintf(id, sizeof(id), "%08lX", (unsigned long)esp_random());
    bootId = String(id);
    prefs.putString("bootid", bootId);
  }
  loadPending();

  // If no Wi-Fi saved, start configuration portal
  if (wifiSsid.length() == 0) {
    startConfigPortal();
  }

  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());

  unsigned long startAttempt = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - startAttempt < 15000) {
    digitalWrite(STATUS_LED_PIN, !digitalRead(STATUS_LED_PIN)); // Blink LED during connection attempt
    delay(500);
    Serial.print(".");
  }

  if (WiFi.status() != WL_CONNECTED) {
    startConfigPortal();
  }

  // Solid ON when Wi-Fi connected!
  updateWifiStatusLed();

  udp.begin(UDP_PORT);

  Serial.println("\nWiFi Connected! IP: " + WiFi.localIP().toString());

  webSocket.begin();
  webSocket.enableHeartbeat(2000, 3000, 2);
  webSocket.onEvent(webSocketEvent);
}

void loop() {
  handleUdpDiscovery();

  // Check if physical BOOT button (GPIO 0) is pressed and held for 3 seconds to reset Wi-Fi
  if (digitalRead(RESET_BUTTON_PIN) == LOW) {
    unsigned long pressStart = millis();
    while (digitalRead(RESET_BUTTON_PIN) == LOW) {
      delay(100);
      if (millis() - pressStart > 3000) { // Held for 3 seconds
        Serial.println("\n--- WIFI RESET BUTTON HELD FOR 3 SECONDS ---");
        Serial.println("Clearing WiFi credentials and restarting in AP Mode...");

        prefs.begin("alarm", false);
        prefs.remove("ssid");
        prefs.remove("pass");

        digitalWrite(STATUS_LED_PIN, LOW);
        digitalWrite(BUZZER_PIN, HIGH);
        delay(300);
        digitalWrite(BUZZER_PIN, LOW);

        ESP.restart();
      }
    }
  }

  webSocket.loop();

  unsigned long currentMillis = millis();

  // Periodically verify and maintain Wi-Fi Status LED state
  if (currentMillis - lastLedCheck >= 1000) {
    lastLedCheck = currentMillis;
    updateWifiStatusLed();
  }

  if (currentMillis - lastSensorCheck >= SENSOR_INTERVAL) {
    lastSensorCheck = currentMillis;
    bool detected = digitalRead(PIR_PIN) == HIGH;

    if (detected && !motionActive) {
      motionActive = true;
      if (armed) {
        alarmTriggered = true; // Latches permanently until explicit SILENCE or DISARM command!
        buzzerMuted = false;
        updateBuzzer();
        createMotionEvent();
      }
      Serial.println("MOTION STARTED -> Pin 21 = HIGH (Alarm Ringing)");
    } else if (!detected && motionActive) {
      motionActive = false;
      notifyMotionEnded();
    }
  }

  if (pending && pendingEvent.length() > 0 && currentMillis - lastRetry >= RETRY_INTERVAL) {
    lastRetry = currentMillis;
    sendAuthenticated(pendingEvent);
  }
}
