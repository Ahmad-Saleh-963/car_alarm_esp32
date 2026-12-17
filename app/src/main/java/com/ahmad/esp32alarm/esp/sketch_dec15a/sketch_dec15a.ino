/*
  ESP32 Secure Alarm System Firmware v3.0 (Liquid Glass Edition)
  Features:
  - Dual WiFi: Saved credentials (NVS) -> Auto Fallback to AP Portal (192.168.4.1)
  - UDP Auto-Discovery Service on Port 4210
  - WebSocket Server on Port 81 with Token Authentication
  - Hardware Control: Active Buzzer (GPIO 21), Motion/PIR (GPIO 27), Onboard LED (GPIO 2), Boot/Reset Button (GPIO 0)
  - Long Press (3s) on GPIO 0 (BOOT button) to clear WiFi settings & enter AP setup mode ("حفظ الشبكة")
*/

#include <WiFi.h>
#include <WebSocketsServer.h>
#include <WiFiAP.h>
#include <WebServer.h>
#include <Preferences.h>
#include <WiFiUdp.h>

#define BUZZER_PIN 21 // GPIO 21 for Buzzer
#define PIR_PIN    27 // GPIO 27 for Motion Sensor / PIR
#define LED_PIN    2  // Onboard LED (GPIO 2)
#define BUTTON_PIN 0  // BOOT/FLASH Button (GPIO 0) for Long Press Reset

#define UDP_PORT 4210
#define WS_PORT 81

// Access Point Default Portal Config
const char* AP_SSID = "......";
const char* AP_PASS = "ahmadsaleh";

WebSocketsServer webSocket = WebSocketsServer(WS_PORT);
WebServer portalServer(80);
Preferences prefs;
WiFiUDP udp;

String appToken = "ahmadsaleh"; // Default token, overridden by NVS
String wifiSsid = "";
String wifiPass = "";

bool armed = false;
bool alarmTriggered = false;
bool buzzerMuted = false;
bool manualBuzzerActive = false;
bool autoBuzzerEnabled = true;

unsigned long bootTimestamp = 0;
String bootId = "";
unsigned long eventSequence = 0;

#define MAX_CLIENTS 5
bool clientAuthenticated[MAX_CLIENTS] = {false};

// Non-blocking LED blink timer for AP / No-Network mode
unsigned long lastLedBlinkTime = 0;
bool ledState = false;

// Button long press variables for Factory Reset / Clear WiFi
unsigned long buttonPressStartTime = 0;
bool buttonWasPressed = false;
const unsigned long LONG_PRESS_DURATION = 3000; // 3 seconds

// ============================================
// BUZZER CONTROL (Active HIGH Logic: HIGH = ON, LOW = OFF)
// ============================================

void updateBuzzer() {
  bool motionBuzzerActive = armed && alarmTriggered && !buzzerMuted && autoBuzzerEnabled;
  bool shouldBeOn = manualBuzzerActive || motionBuzzerActive;

  if (shouldBeOn) {
    digitalWrite(BUZZER_PIN, HIGH); // HIGH = ON for Buzzer Pin 21
    Serial.println("-> BUZZER PIN 21 = HIGH (BUZZER RINGS ON)");
  } else {
    digitalWrite(BUZZER_PIN, LOW); // LOW = OFF for Buzzer Pin 21
    Serial.println("-> BUZZER PIN 21 = LOW (BUZZER STOPS OFF)");
  }
}

// ============================================
// WEBSOCKET BROADCAST
// ============================================

void sendAuthenticated(String message) {
  for (uint8_t i = 0; i < MAX_CLIENTS; i++) {
    if (clientAuthenticated[i]) {
      webSocket.sendTXT(i, message);
    }
  }
}

void broadcastStatus() {
  String statusStr = armed ? "ARMED" : "DISARMED";
  if (alarmTriggered && armed) statusStr = "ALARM_TRIGGERED";

  String msg = "{";
  msg += "\"event\":\"status_update\",";
  msg += "\"armed\":" + String(armed ? "true" : "false") + ",";
  msg += "\"alarm\":" + String(alarmTriggered ? "true" : "false") + ",";
  bool motionBuzzerActive = armed && alarmTriggered && !buzzerMuted && autoBuzzerEnabled;
  msg += "\"buzzer\":" + String((motionBuzzerActive || manualBuzzerActive) ? "true" : "false") + ",";
  msg += "\"auto_buzzer\":" + String(autoBuzzerEnabled ? "true" : "false") + ",";
  msg += "\"status\":\"" + statusStr + "\"";
  msg += "}";

  sendAuthenticated(msg);
}

// ============================================
// WEBSOCKET EVENT HANDLING
// ============================================

void handleWebSocketEvent(uint8_t num, WStype_t type, uint8_t * payload, size_t length) {
  switch (type) {
    case WStype_DISCONNECTED:
      Serial.printf("[%u] Disconnected!\n", num);
      if (num < MAX_CLIENTS) clientAuthenticated[num] = false;
      break;

    case WStype_CONNECTED: {
      IPAddress ip = webSocket.remoteIP(num);
      Serial.printf("[%u] Connected from %d.%d.%d.%d\n", num, ip[0], ip[1], ip[2], ip[3]);
      if (num < MAX_CLIENTS) clientAuthenticated[num] = false;

      // Prompt client for AUTH token
      String authPrompt = "{\"event\":\"auth_required\",\"message\":\"Please send AUTH <token>\"}";
      webSocket.sendTXT(num, authPrompt);
      break;
    }

    case WStype_TEXT: {
      String text = String((char*)payload);
      text.trim();
      Serial.printf("[%u] Received Text: %s\n", num, text.c_str());

      // 1. Authentication Check (Supports both space and colon delimiters)
      if (text.startsWith("AUTH ") || text.startsWith("AUTH:")) {
        String tokenSent = text.startsWith("AUTH ") ? text.substring(5) : text.substring(5);
        tokenSent.trim();
        if (tokenSent == appToken) {
          if (num < MAX_CLIENTS) clientAuthenticated[num] = true;
          Serial.printf("[%u] AUTH SUCCESS!\n", num);

          String okResp = "{\"event\":\"authenticated\",\"status\":\"" + String(armed ? "ARMED" : "DISARMED") + "\",";
          okResp += "\"armed\":" + String(armed ? "true" : "false") + ",";
          okResp += "\"alarm\":" + String(alarmTriggered ? "true" : "false") + ",";
          okResp += "\"buzzer\":false}";
          webSocket.sendTXT(num, okResp);
          webSocket.sendTXT(num, "{\"event\":\"auth_ok\"}");

          broadcastStatus();
        } else {
          Serial.printf("[%u] AUTH FAILED!\n", num);
          webSocket.sendTXT(num, "{\"event\":\"auth_failed\",\"message\":\"Invalid Token\"}");
          webSocket.disconnect(num);
        }
        return;
      }

      // Must be authenticated to execute commands
      if (num >= MAX_CLIENTS || !clientAuthenticated[num]) {
        webSocket.sendTXT(num, "{\"event\":\"error\",\"message\":\"Unauthorized\"}");
        return;
      }

      // 2. Command Execution
      String command = text;
      command.toUpperCase();

      if (command == "PING") {
        webSocket.sendTXT(num, "PONG");

      } else if (command == "ARM") {
        armed = true;
        alarmTriggered = false;
        buzzerMuted = false;
        manualBuzzerActive = false;
        prefs.putBool("armed", true);
        updateBuzzer();
        broadcastStatus();
        Serial.println("SYSTEM ARMED");

      } else if (command == "DISARM") {
        armed = false;
        alarmTriggered = false;
        buzzerMuted = false;
        manualBuzzerActive = false;
        prefs.putBool("armed", false);
        updateBuzzer();
        broadcastStatus();
        Serial.println("SYSTEM DISARMED");

      } else if (command == "SILENCE") {
        buzzerMuted = true;
        alarmTriggered = false; // Explicit silence turns off buzzer
        manualBuzzerActive = false;
        updateBuzzer();
        String resp = "{\"event\":\"buzzer_silenced\"}";
        sendAuthenticated(resp);
        broadcastStatus();

      } else if (command == "BUZZER_ON") {
        manualBuzzerActive = true;
        updateBuzzer();
        String resp = "{\"event\":\"buzzer_on\"}";
        sendAuthenticated(resp);
        broadcastStatus();

      } else if (command == "BUZZER_OFF") {
        manualBuzzerActive = false;
        updateBuzzer();
        String resp = "{\"event\":\"buzzer_off\"}";
        sendAuthenticated(resp);
        broadcastStatus();

      } else if (command == "AUTO_BUZZER_ON") {
        autoBuzzerEnabled = true;
        prefs.putBool("auto_buzzer", true);
        updateBuzzer();
        String resp = "{\"event\":\"auto_buzzer_on\"}";
        sendAuthenticated(resp);
        Serial.println("AUTO BUZZER ON MOTION ENABLED");

      } else if (command == "AUTO_BUZZER_OFF") {
        autoBuzzerEnabled = false;
        prefs.putBool("auto_buzzer", false);
        updateBuzzer();
        String resp = "{\"event\":\"auto_buzzer_off\"}";
        sendAuthenticated(resp);
        Serial.println("AUTO BUZZER ON MOTION DISABLED (MANUAL ONLY)");

      } else if (command == "STATUS") {
        broadcastStatus();
      }
      break;
    }
    default:
      break;
  }
}

// ============================================
// MOTION / PIR SENSOR CHECK (WITH DEBOUNCE)
// ============================================

unsigned long lastMotionCheck = 0;
bool lastPirState = LOW;
unsigned long lastMotionTriggerTime = 0;
const unsigned long MOTION_COOLDOWN = 3000; // 3 seconds cooldown between motion triggers

void checkMotionSensor() {
  if (!armed) return;

  bool currentPirState = digitalRead(PIR_PIN);

  // Trigger motion alarm on HIGH state transition with robust debounce & cooldown
  if (currentPirState == HIGH && lastPirState == LOW) {
    unsigned long now = millis();
    if (now - lastMotionTriggerTime > MOTION_COOLDOWN) {
      lastMotionTriggerTime = now;
      Serial.println("🚨 MOTION DETECTED ON PIR SENSOR (GPIO 27)!");
      alarmTriggered = true;
      buzzerMuted = false; // Reset silence override on new motion event
      updateBuzzer();

      eventSequence++;
      String motionMsg = "{";
      motionMsg += "\"event\":\"motion_detected\",";
      motionMsg += "\"boot_id\":\"" + bootId + "\",";
      motionMsg += "\"sequence\":" + String(eventSequence) + ",";
      motionMsg += "\"timestamp\":" + String(millis());
      motionMsg += "}";

      sendAuthenticated(motionMsg);
    }
  }

  lastPirState = currentPirState;
}

// ============================================
// UDP AUTO-DISCOVERY SERVICE
// ============================================

void handleUdpDiscovery() {
  int packetSize = udp.parsePacket();
  if (packetSize) {
    char packetBuffer[256];
    int len = udp.read(packetBuffer, 255);
    if (len > 0) packetBuffer[len] = 0;

    String msg = String(packetBuffer);
    if (msg.indexOf("DISCOVER_ESP32_ALARM") >= 0) {
      Serial.printf("UDP Discovery Probe Received from %s\n", udp.remoteIP().toString().c_str());

      String reply = "ESP32_ALARM_DISCOVERY:" + WiFi.localIP().toString() + ":" + String(WS_PORT);
      udp.beginPacket(udp.remoteIP(), udp.remotePort());
      udp.print(reply);
      udp.endPacket();
    }
  }
}

// ============================================
// WEB PORTAL CONFIGURATION HANDLERS
// ============================================

void handlePortalRoot() {
  String html = "<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1.0'>";
  html += "<title>إعدادات ESP32 Security Hub</title>";
  html += "<style>body{font-family:Arial,sans-serif;background:#0F172A;color:#FFF;padding:20px;text-align:center;}";
  html += ".card{background:#1E293B;padding:20px;border-radius:16px;max-width:400px;margin:auto;box-shadow:0 8px 24px rgba(0,0,0,0.4);}";
  html += "input{width:90%;padding:10px;margin:10px 0;border-radius:8px;border:1px solid #334155;background:#0F172A;color:#FFF;}";
  html += "button{background:#38BDF8;color:#000;font-weight:bold;padding:12px 24px;border:none;border-radius:8px;cursor:pointer;width:95%;}";
  html += "</style></head><body><div class='card'>";
  html += "<h2>🛡️ إعدادات ESP32 Security Hub</h2>";
  html += "<form action='/save' method='POST'>";
  html += "<label>اسم شبكة الواي فاي (SSID):</label><br><input type='text' name='ssid' value='" + wifiSsid + "' required><br>";
  html += "<label>كلمة سر الواي فاي:</label><br><input type='password' name='pass' value='" + wifiPass + "'><br>";
  html += "<label>كلمة سر التطبيق (Token):</label><br><input type='text' name='token' value='" + appToken + "' required><br>";
  html += "<button type='submit'>حفظ وإعادة التشغيل 🔄</button>";
  html += "</form></div></body></html>";

  portalServer.send(200, "text/html", html);
}

void handlePortalSave() {
  if (portalServer.hasArg("ssid") && portalServer.hasArg("token")) {
    wifiSsid = portalServer.arg("ssid");
    wifiPass = portalServer.arg("pass");
    appToken = portalServer.arg("token");

    prefs.putString("wifi_ssid", wifiSsid);
    prefs.putString("wifi_pass", wifiPass);
    prefs.putString("app_token", appToken);

    // Turn off LED during save / restart
    digitalWrite(LED_PIN, LOW);

    String resp = "<!DOCTYPE html><html dir='rtl' lang='ar'><head><meta charset='UTF-8'></head><body style='background:#0F172A;color:#FFF;text-align:center;padding:50px;'>";
    resp += "<h2>✅ تم حفظ البيانات بنجاح!</h2><p>جاري إعادة تشغيل ESP32 للاتصال بشبكة منزلك...</p></body></html>";
    portalServer.send(200, "text/html", resp);

    delay(2000);
    ESP.restart();
  } else {
    portalServer.send(400, "text/plain", "Missing Arguments");
  }
}

// ============================================
// BUTTON LONG PRESS MONITOR (GPIO 0 / BOOT BUTTON)
// ============================================

void checkPhysicalButton() {
  bool isPressed = (digitalRead(BUTTON_PIN) == LOW);

  if (isPressed) {
    if (!buttonWasPressed) {
      buttonWasPressed = true;
      buttonPressStartTime = millis();
    } else {
      if (millis() - buttonPressStartTime >= LONG_PRESS_DURATION) {
        Serial.println("⚠️ LONG PRESS DETECTED (3s)! Factory Reset: Clearing WiFi credentials & entering AP Portal...");

        for (int i = 0; i < 3; i++) {
          digitalWrite(BUZZER_PIN, HIGH);
          digitalWrite(LED_PIN, HIGH);
          delay(100);
          digitalWrite(BUZZER_PIN, LOW);
          digitalWrite(LED_PIN, LOW);
          delay(100);
        }

        prefs.remove("wifi_ssid");
        prefs.remove("wifi_pass");
        prefs.remove("app_token");

        delay(500);
        ESP.restart();
      }
    }
  } else {
    buttonWasPressed = false;
  }
}

// ============================================
// SETUP & LOOP
// ============================================

void setup() {
  Serial.begin(115200);
  delay(500);
  Serial.println("\n--- ESP32 SECURITY ALARM FIRMWARE v3.0 ---");

  pinMode(BUZZER_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW); // Active HIGH initial state: LOW = OFF

  pinMode(PIR_PIN, INPUT);

  pinMode(LED_PIN, OUTPUT);
  digitalWrite(LED_PIN, LOW);

  pinMode(BUTTON_PIN, INPUT_PULLUP);

  // Initialize NVS Preferences
  prefs.begin("esp32alarm", false);
  wifiSsid = prefs.getString("wifi_ssid", "");
  wifiPass = prefs.getString("wifi_pass", "");
  appToken = prefs.getString("app_token", "ahmadsaleh");
  armed    = prefs.getBool("armed", false);
  autoBuzzerEnabled = prefs.getBool("auto_buzzer", true);

  bootTimestamp = millis();
  bootId = String(ESP.getEfuseMac(), HEX);

  // Attempt WiFi Connection
  if (wifiSsid.length() > 0) {
    Serial.printf("Connecting to saved WiFi: %s\n", wifiSsid.c_str());
    WiFi.mode(WIFI_STA);
    WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());

    int_fast8_t attempts = 0;
    while (WiFi.status() != WL_CONNECTED && attempts < 20) {
      digitalWrite(LED_PIN, !digitalRead(LED_PIN));
      delay(200);
      Serial.print(".");
      attempts++;
    }
    Serial.println();
  }

  // Fallback to AP Portal if STA failed or no credentials
  if (WiFi.status() != WL_CONNECTED) {
    Serial.println("WiFi STA Connection Failed or Empty! Starting Access Point Captive Portal...");
    WiFi.mode(WIFI_AP);
    WiFi.softAP(AP_SSID, AP_PASS);

    IPAddress apIP = WiFi.softAPIP();
    Serial.printf("AP Started! Connect to WiFi '%s' (Pass: %s) -> Open Browser at http://%s\n",
                  AP_SSID, AP_PASS, apIP.toString().c_str());

    portalServer.on("/", HTTP_GET, handlePortalRoot);
    portalServer.on("/save", HTTP_POST, handlePortalSave);
    portalServer.begin();
  } else {
    Serial.printf("WiFi Connected Successfully! IP Address: %s\n", WiFi.localIP().toString().c_str());

    digitalWrite(LED_PIN, HIGH);

    digitalWrite(BUZZER_PIN, HIGH);
    delay(100);
    digitalWrite(BUZZER_PIN, LOW);

    webSocket.begin();
    webSocket.onEvent(handleWebSocketEvent);
    Serial.printf("WebSocket Server started on Port %d\n", WS_PORT);

    udp.begin(UDP_PORT);
    Serial.printf("UDP Auto-Discovery Service started on Port %d\n", UDP_PORT);
  }

  updateBuzzer();
}

void loop() {
  checkPhysicalButton();

  if (WiFi.getMode() == WIFI_AP) {
    portalServer.handleClient();

    if (millis() - lastLedBlinkTime >= 120) {
      lastLedBlinkTime = millis();
      ledState = !ledState;
      digitalWrite(LED_PIN, ledState ? HIGH : LOW);
    }
  } else {
    webSocket.loop();
    handleUdpDiscovery();
    checkMotionSensor();

    digitalWrite(LED_PIN, HIGH);
  }

  delay(5);
}
