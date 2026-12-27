/*
  ==========================================================
  ESP32 SECURE ALARM SYSTEM V6.2
  TONE NOTE FIX + LEDC COMPATIBILITY + RELIABILITY
  ==========================================================

  HARDWARE:
  BUZZER : GPIO 21 (Passive Buzzer)
  PIR    : GPIO 13
  LED    : GPIO 2
  BUTTON : GPIO 0 (BOOT)

  NETWORK:
  WebSocket : Port 81
  UDP       : Port 4210
  Portal    : Port 80

  FLUTTER PROTOCOL:
  Existing commands, JSON events and UDP discovery preserved.

  ESP32 CORE:
  Arduino-ESP32 Core 2.x and 3.x

  IMPORTANT:
  getTuneNotes() removed to avoid ToneNote prototype issue.
  ==========================================================
*/

#include <WiFi.h>
#include <WebSocketsServer.h>
#include <WebServer.h>
#include <Preferences.h>
#include <WiFiUdp.h>
#include <esp_arduino_version.h>

// ==========================================================
// HARDWARE
// ==========================================================

#define BUZZER_PIN 21
#define PIR_PIN 13
#define LED_PIN 2
#define BUTTON_PIN 0

#define UDP_PORT 4210
#define WS_PORT 81
#define MAX_CLIENTS 5

// ==========================================================
// NETWORK SETTINGS
// ==========================================================

const char* AP_SSID = "ESP32_ALARM_SETUP";
const char* AP_PASS = "ahmadsaleh";
const char* DEFAULT_TOKEN = "ahmadsaleh";

// ==========================================================
// TIMING
// ==========================================================

static const uint32_t PIR_STARTUP_WARMUP_MS = 60000UL;
static const uint32_t PIR_READY_LOW_MS = 3000UL;
static const uint32_t PIR_CONFIRM_MS = 1800UL;
static const uint32_t PIR_REARM_LOW_MS = 3500UL;
static const uint32_t PIR_SAMPLE_INTERVAL_MS = 10UL;
static const uint32_t PIR_STUCK_WARNING_MS = 30000UL;
static const uint32_t MOTION_COOLDOWN_MS = 5000UL;

// Wi-Fi recovery is deliberately slower than the main loop. Never call
// WiFi.begin() repeatedly while the ESP-IDF station is still connecting.
static const uint32_t WIFI_CONNECT_TIMEOUT_MS = 30000UL;
static const uint32_t WIFI_RETRY_DELAY_MS = 2000UL;
static const uint32_t WIFI_AP_RETRY_INTERVAL_MS = 10000UL;

static const uint32_t BUTTON_DEBOUNCE_MS = 40UL;
static const uint32_t BUTTON_LONG_PRESS_MS = 3000UL;

static const uint32_t MEMORY_CHECK_INTERVAL_MS = 60000UL;
static const uint32_t RESTART_DELAY_MS = 1200UL;

// ==========================================================
// NETWORK OBJECTS
// ==========================================================

WebSocketsServer webSocket(WS_PORT);
WebServer portalServer(80);
Preferences prefs;
WiFiUDP udp;

bool clientAuthenticated[MAX_CLIENTS] = {false};

bool networkServicesStarted = false;
bool udpStarted = false;
bool portalStarted = false;
bool apStarted = false;
bool wifiEverConnected = false;
bool wifiAttemptInProgress = false;
bool wifiRecoveryDisconnectIssued = false;

uint32_t wifiAttemptStartedAt = 0;
uint32_t wifiNextRetryAt = 0;
uint32_t lastMemoryCheck = 0;
uint32_t lastAPAttempt = 0;

// ==========================================================
// SYSTEM SETTINGS
// ==========================================================

String appToken = DEFAULT_TOKEN;
String wifiSsid = "";
String wifiPass = "";
String bootId = "";

bool armed = false;
bool alarmTriggered = false;
bool buzzerMuted = false;
bool manualBuzzerActive = false;
bool autoBuzzerEnabled = true;

uint32_t eventSequence = 0;

// ==========================================================
// BUZZER LEDC COMPATIBILITY
// ==========================================================

#if ESP_ARDUINO_VERSION_MAJOR >= 3

bool buzzerPwmReady = false;

void initBuzzerPWM() {

  buzzerPwmReady = ledcAttach(
    BUZZER_PIN,
    2000,
    10
  );

  if (buzzerPwmReady) {
    Serial.println("[BUZZER] LEDC initialized - Core 3.x");
  } else {
    Serial.println("[BUZZER] ERROR: LEDC initialization failed");
  }
}

void buzzerTone(uint32_t frequency) {

  if (!buzzerPwmReady) return;

  if (frequency == 0) {
    ledcWriteTone(BUZZER_PIN, 0);
    return;
  }

  ledcWriteTone(BUZZER_PIN, frequency);
}

void buzzerStop() {

  if (!buzzerPwmReady) return;

  ledcWriteTone(BUZZER_PIN, 0);
}

#else

#define BUZZER_LEDC_CHANNEL 0

bool buzzerPwmReady = false;

void initBuzzerPWM() {

  double result = ledcSetup(
          BUZZER_LEDC_CHANNEL,
          2000,
          10
  );

  if (result > 0) {

    ledcAttachPin(
            BUZZER_PIN,
            BUZZER_LEDC_CHANNEL
    );

    buzzerPwmReady = true;

    Serial.println("[BUZZER] LEDC initialized - Core 2.x");

  } else {

    Serial.println("[BUZZER] ERROR: LEDC initialization failed");
  }
}

void buzzerTone(uint32_t frequency) {

  if (!buzzerPwmReady) return;

  ledcWriteTone(
          BUZZER_LEDC_CHANNEL,
          frequency
  );
}

void buzzerStop() {

  if (!buzzerPwmReady) return;

  ledcWriteTone(
          BUZZER_LEDC_CHANNEL,
          0
  );
}

#endif

// ==========================================================
// DEFERRED RESTART
// ==========================================================

bool restartPending = false;
uint32_t restartAt = 0;

void scheduleRestart() {

  restartPending = true;

  restartAt = millis() + RESTART_DELAY_MS;
}

void checkScheduledRestart() {

  if (!restartPending) return;

  if ((int32_t)(millis() - restartAt) >= 0) {
    ESP.restart();
  }
}

// ==========================================================
// BUZZER TUNES
// ==========================================================

enum BuzzerTuneId {

    TUNE_BIRTHDAY,
    TUNE_ARCADE,
    TUNE_ALARM,
    TUNE_CONTINUOUS,
    TUNE_POLICE,
    TUNE_DOUBLE_PULSE,
    TUNE_COUNT
};

// ==========================================================
// TONE NOTE STRUCTURE
// IMPORTANT: No function uses ToneNote in its signature.
// ==========================================================

struct ToneNote {

    uint16_t frequency;
    uint16_t durationMs;
};

// ==========================================================
// TUNE DATA
// ==========================================================

const ToneNote birthdayNotes[] = {

        {262,260},{262,140},{294,400},{262,400},
        {349,400},{330,650},

        {262,260},{262,140},{294,400},{262,400},
        {392,400},{349,650},

        {262,260},{262,140},{523,400},{440,400},
        {349,400},{330,400},{294,650},

        {466,260},{466,140},{440,400},{349,400},
        {392,400},{349,650}
};

const ToneNote arcadeNotes[] = {

        {659,180},{784,180},{988,280},{784,180},
        {880,180},{698,180},{784,360},{0,100},
        {988,180},{1175,180},{1047,360}
};

const ToneNote alarmNotes[] = {

        {880,280},{0,100},{660,280},{0,100}
};

const ToneNote policeNotes[] = {

        {700,500},{1000,500}
};

const ToneNote doublePulseNotes[] = {

        {1200,120},{0,100},{1200,120},{0,520}
};

uint8_t alarmTuneId = TUNE_ALARM;
uint8_t manualTuneId = TUNE_ALARM;

bool buzzerEngineActive = false;

uint8_t buzzerEngineTuneId = TUNE_COUNT;
uint8_t buzzerNoteIndex = 0;

uint32_t buzzerNextNoteAt = 0;

// ==========================================================
// TUNE PARSER
// ==========================================================

bool parseTuneId(String name, uint8_t &id) {

  name.trim();
  name.toUpperCase();

  if (name == "BIRTHDAY") {
    id = TUNE_BIRTHDAY;
  }

  else if (name == "ARCADE") {
    id = TUNE_ARCADE;
  }

  else if (name == "ALARM") {
    id = TUNE_ALARM;
  }

  else if (name == "CONTINUOUS") {
    id = TUNE_CONTINUOUS;
  }

  else if (name == "POLICE") {
    id = TUNE_POLICE;
  }

  else if (name == "DOUBLE_PULSE") {
    id = TUNE_DOUBLE_PULSE;
  }

  else {
    return false;
  }

  return true;
}

// ==========================================================
// BUZZER ENGINE
// ==========================================================

void stopBuzzerEngine() {

  buzzerStop();

  buzzerEngineActive = false;
  buzzerEngineTuneId = TUNE_COUNT;

  buzzerNextNoteAt = 0;
  buzzerNoteIndex = 0;
}

void startBuzzerTune(uint8_t tuneId) {

  if (tuneId >= TUNE_COUNT) return;

  manualTuneId = tuneId;
  manualBuzzerActive = true;

  stopBuzzerEngine();
}

// ==========================================================
// BUZZER UPDATE
// ToneNote selection is performed locally here.
// ==========================================================

void updateBuzzer() {

  bool motionBuzzerActive =
          armed &&
                  alarmTriggered &&
                  !buzzerMuted &&
                  autoBuzzerEnabled;

  bool shouldBeOn =
          manualBuzzerActive ||
                  motionBuzzerActive;

  uint8_t targetTuneId =
          manualBuzzerActive ? manualTuneId : alarmTuneId;

  if (!shouldBeOn) {

    if (buzzerEngineActive) {
      stopBuzzerEngine();
    }

    return;
  }

  if (targetTuneId >= TUNE_COUNT) {
    stopBuzzerEngine();
    return;
  }

  if (!buzzerEngineActive ||
          buzzerEngineTuneId != targetTuneId) {

    stopBuzzerEngine();

    buzzerEngineActive = true;
    buzzerEngineTuneId = targetTuneId;

    buzzerNoteIndex = 0;
    buzzerNextNoteAt = 0;

    if (targetTuneId == TUNE_CONTINUOUS) {

      buzzerTone(1200);

      return;
    }
  }

  if (targetTuneId == TUNE_CONTINUOUS) {
    return;
  }

  uint32_t now = millis();

  if (buzzerNextNoteAt != 0 &&
          (int32_t)(now - buzzerNextNoteAt) < 0) {

    return;
  }

  // --------------------------------------------------------
  // LOCAL TUNE SELECTION
  // --------------------------------------------------------

  const ToneNote* notes = NULL;
  uint8_t noteCount = 0;

  switch (targetTuneId) {

    case TUNE_BIRTHDAY:

      notes = birthdayNotes;

          noteCount =
                  sizeof(birthdayNotes) /
                          sizeof(birthdayNotes[0]);

          break;

    case TUNE_ARCADE:

      notes = arcadeNotes;

          noteCount =
                  sizeof(arcadeNotes) /
                          sizeof(arcadeNotes[0]);

          break;

    case TUNE_ALARM:

      notes = alarmNotes;

          noteCount =
                  sizeof(alarmNotes) /
                          sizeof(alarmNotes[0]);

          break;

    case TUNE_POLICE:

      notes = policeNotes;

          noteCount =
                  sizeof(policeNotes) /
                          sizeof(policeNotes[0]);

          break;

    case TUNE_DOUBLE_PULSE:

      notes = doublePulseNotes;

          noteCount =
                  sizeof(doublePulseNotes) /
                          sizeof(doublePulseNotes[0]);

          break;

    default:

      notes = NULL;
          noteCount = 0;

          break;
  }

  if (notes == NULL || noteCount == 0) {

    stopBuzzerEngine();

    return;
  }

  if (buzzerNoteIndex >= noteCount) {
    buzzerNoteIndex = 0;
  }

  const ToneNote& note = notes[buzzerNoteIndex];

  if (note.frequency == 0) {

    buzzerStop();

  } else {

    buzzerTone(note.frequency);
  }

  buzzerNextNoteAt = now + note.durationMs;

  buzzerNoteIndex =
          (buzzerNoteIndex + 1) % noteCount;
}

// ==========================================================
// PIR STATE MACHINE
// ==========================================================

enum PirState {

    PIR_WARMUP,
    PIR_WAIT_INITIAL_LOW,
    PIR_READY,
    PIR_WAIT_REARM
};

PirState pirState = PIR_WARMUP;

uint32_t pirStartupTime = 0;
uint32_t pirLowSince = 0;
uint32_t pirHighSince = 0;

uint32_t lastPirSampleAt = 0;
uint32_t lastMotionTriggerTime = 0;
uint32_t pirHighWarningTime = 0;

bool pirLowTimerActive = false;
bool pirHighTimerActive = false;

bool pirWarningPrinted = false;
bool pirStuckWarningPrinted = false;

bool hasMotionTriggered = false;

// ==========================================================
// PIR INITIALIZATION
// ==========================================================

void resetPirState() {

  pirState = PIR_WAIT_INITIAL_LOW;

  pirLowSince = 0;
  pirHighSince = 0;
  pirHighWarningTime = 0;

  pirLowTimerActive = false;
  pirHighTimerActive = false;

  pirWarningPrinted = false;
  pirStuckWarningPrinted = false;
}

void preparePirForArming() {

  resetPirState();

  Serial.println();
  Serial.println("[PIR] Arming: waiting for stable LOW");
}

// ==========================================================
// LED MANAGEMENT
// ==========================================================

bool ledState = false;

uint32_t lastLedBlinkTime = 0;

void setLed(bool state) {

  if (ledState == state) return;

  ledState = state;

  digitalWrite(
          LED_PIN,
          state ? HIGH : LOW
  );
}

bool isAPMode() {
  return apStarted;
}

void updateLedIndicator() {

  uint32_t now = millis();

  if (isAPMode()) {

    if (now - lastLedBlinkTime >= 300UL) {

      lastLedBlinkTime = now;

      setLed(!ledState);
    }

    return;
  }

  if (armed && alarmTriggered) {

    if (now - lastLedBlinkTime >= 180UL) {

      lastLedBlinkTime = now;

      setLed(!ledState);
    }

    return;
  }

  setLed(armed);
}

// ==========================================================
// ALARM EVENT
// ==========================================================

void triggerMotionEvent(uint32_t now) {

  lastMotionTriggerTime = now;
  hasMotionTriggered = true;

  Serial.println();
  Serial.println("================================");
  Serial.println("MOTION DETECTED!");
  Serial.println("PIR GPIO 13 CONFIRMED");
  Serial.println("================================");

  alarmTriggered = true;
  buzzerMuted = false;

  updateBuzzer();
  updateLedIndicator();

  eventSequence++;

  String msg = "{";

  msg += "\"event\":\"motion_detected\",";
  msg += "\"boot_id\":\"" + bootId + "\",";
  msg += "\"sequence\":" + String(eventSequence) + ",";
  msg += "\"timestamp\":" + String(now);

  msg += "}";

  for (uint8_t i = 0; i < MAX_CLIENTS; i++) {

    if (clientAuthenticated[i]) {
      webSocket.sendTXT(i, msg);
    }
  }
}

// ==========================================================
// PIR PROCESSING
// ==========================================================

void checkMotionSensor() {

  uint32_t now = millis();

  if (!armed) return;

  if (now - lastPirSampleAt < PIR_SAMPLE_INTERVAL_MS) {
    return;
  }

  lastPirSampleAt = now;

  bool pirHigh = digitalRead(PIR_PIN) == HIGH;

  // STARTUP WARMUP

  if (now - pirStartupTime < PIR_STARTUP_WARMUP_MS) {

    pirState = PIR_WARMUP;

    pirLowTimerActive = false;
    pirHighTimerActive = false;

    if (!pirWarningPrinted) {

      Serial.println(
              "[PIR] Startup warmup - detection disabled"
      );

      pirWarningPrinted = true;
    }

    return;
  }

  // EXIT WARMUP

  if (pirState == PIR_WARMUP) {

    resetPirState();

    Serial.println("[PIR] Warmup complete");
  }

  // INITIAL LOW STABILIZATION

  if (pirState == PIR_WAIT_INITIAL_LOW) {

    if (!pirHigh) {

      if (!pirLowTimerActive) {

        pirLowSince = now;

        pirLowTimerActive = true;
      }

      if (now - pirLowSince >= PIR_READY_LOW_MS) {

        pirState = PIR_READY;

        pirLowTimerActive = false;
        pirHighTimerActive = false;

        pirStuckWarningPrinted = false;

        Serial.println(
                "[PIR] READY - stable LOW confirmed"
        );
      }

    } else {

      pirLowTimerActive = false;

      if (pirHighWarningTime == 0) {
        pirHighWarningTime = now;
      }

      if (!pirStuckWarningPrinted &&
              now - pirHighWarningTime >= PIR_STUCK_WARNING_MS) {

        pirStuckWarningPrinted = true;

        Serial.println(
                "[PIR WARNING] HIGH remained active during initialization"
        );

        Serial.println(
                "[PIR WARNING] Waiting for stable LOW - no alarm generated"
        );
      }
    }

    return;
  }

  // HIGH DETECTION

  if (pirState == PIR_READY) {

    if (pirHigh) {

      if (!pirHighTimerActive) {

        pirHighSince = now;

        pirHighTimerActive = true;

        return;
      }

      if (now - pirHighSince >= PIR_CONFIRM_MS) {

        pirState = PIR_WAIT_REARM;

        pirHighTimerActive = false;
        pirLowTimerActive = false;

        if (hasMotionTriggered &&
                now - lastMotionTriggerTime < MOTION_COOLDOWN_MS) {

          Serial.println(
                  "[PIR] Event ignored: cooldown active"
          );

          return;
        }

        triggerMotionEvent(now);

        return;
      }

    } else {

      pirHighTimerActive = false;
    }

    return;
  }

  // REARM AFTER STABLE LOW

  if (pirState == PIR_WAIT_REARM) {

    if (!pirHigh) {

      if (!pirLowTimerActive) {

        pirLowSince = now;

        pirLowTimerActive = true;
      }

      if (now - pirLowSince >= PIR_REARM_LOW_MS) {

        pirState = PIR_READY;

        pirLowTimerActive = false;
        pirHighTimerActive = false;

        Serial.println(
                "[PIR] Rearmed - stable LOW confirmed"
        );
      }

    } else {

      pirLowTimerActive = false;
    }
  }
}

// ==========================================================
// STATUS MANAGEMENT
// ==========================================================

void sendAuthenticated(String message) {

  for (uint8_t i = 0; i < MAX_CLIENTS; i++) {

    if (clientAuthenticated[i]) {
      webSocket.sendTXT(i, message);
    }
  }
}

String getStatusString() {

  if (alarmTriggered && armed) {
    return "ALARM_TRIGGERED";
  }

  return armed ? "ARMED" : "DISARMED";
}

bool isBuzzerActuallyActive() {

  bool motionBuzzerActive =
          armed &&
                  alarmTriggered &&
                  !buzzerMuted &&
                  autoBuzzerEnabled;

  return motionBuzzerActive || manualBuzzerActive;
}

void broadcastStatus() {

  String msg = "{";

  msg += "\"event\":\"status_update\",";

  msg += "\"armed\":";
  msg += armed ? "true" : "false";

  msg += ",\"alarm\":";
  msg += alarmTriggered ? "true" : "false";

  msg += ",\"buzzer\":";
  msg += isBuzzerActuallyActive() ? "true" : "false";

  msg += ",\"auto_buzzer\":";
  msg += autoBuzzerEnabled ? "true" : "false";

  msg += ",\"status\":\"";
  msg += getStatusString();

  msg += "\"}";

  sendAuthenticated(msg);
}

// ==========================================================
// AUTHENTICATION RESPONSE
// ==========================================================

void sendAuthResponse(uint8_t num) {

  String response = "{";

  response += "\"event\":\"authenticated\",";
  response += "\"status\":\"";

  response += getStatusString();

  response += "\",\"armed\":";

  response += armed ? "true" : "false";

  response += ",\"alarm\":";
  response += alarmTriggered ? "true" : "false";

  response += ",\"buzzer\":";
  response += isBuzzerActuallyActive() ? "true" : "false";

  response += "}";

  webSocket.sendTXT(num, response);

  webSocket.sendTXT(
          num,
          "{\"event\":\"auth_ok\"}"
  );

  broadcastStatus();
}

// ==========================================================
// WEBSOCKET HANDLER
// ==========================================================

void handleWebSocketEvent(
        uint8_t num,
        WStype_t type,
        uint8_t *payload,
        size_t length
) {

  if (num >= MAX_CLIENTS) return;

  switch (type) {

    case WStype_DISCONNECTED:

      clientAuthenticated[num] = false;

          Serial.printf(
                  "[WS %u] Disconnected\n",
                  num
          );

          break;

    case WStype_CONNECTED: {

      clientAuthenticated[num] = false;

      IPAddress ip = webSocket.remoteIP(num);

      Serial.printf(
              "[WS %u] Connected from %s\n",
              num,
              ip.toString().c_str()
      );

      webSocket.sendTXT(
              num,
              "{\"event\":\"auth_required\",\"message\":\"Please send AUTH <token>\"}"
      );

      break;
    }

    case WStype_TEXT: {

      if (length == 0 || length > 512) {

        webSocket.sendTXT(
                num,
                "{\"event\":\"error\",\"message\":\"Invalid message length\"}"
        );

        return;
      }

      String text = "";

      text.reserve(length + 1);

      for (size_t i = 0; i < length; i++) {
        text += (char)payload[i];
      }

      text.trim();

      // AUTHENTICATION

      if (text.startsWith("AUTH ") ||
              text.startsWith("AUTH:")) {

        String tokenSent = text.substring(5);

        tokenSent.trim();

        if (tokenSent.length() > 0 &&
                tokenSent == appToken) {

          clientAuthenticated[num] = true;

          sendAuthResponse(num);

          Serial.printf(
                  "[WS %u] AUTH SUCCESS\n",
                  num
          );

        } else {

          clientAuthenticated[num] = false;

          webSocket.sendTXT(
                  num,
                  "{\"event\":\"auth_failed\",\"message\":\"Invalid Token\"}"
          );

          webSocket.disconnect(num);
        }

        return;
      }

      // AUTH REQUIRED

      if (!clientAuthenticated[num]) {

        webSocket.sendTXT(
                num,
                "{\"event\":\"error\",\"message\":\"Unauthorized\"}"
        );

        return;
      }

      String command = text;

      command.toUpperCase();

      if (command != "PING") {

        Serial.printf(
                "[WS %u] Command: %s\n",
                num,
                command.c_str()
        );
      }

      // PING

      if (command == "PING") {

        webSocket.sendTXT(num, "PONG");
      }

        // ARM

      else if (command == "ARM") {

        armed = true;

        alarmTriggered = false;
        buzzerMuted = false;
        manualBuzzerActive = false;

        preparePirForArming();

        if (!prefs.putBool("armed", true)) {
          Serial.println(
                  "[NVS] WARNING: Failed to save armed state"
          );
        }

        updateBuzzer();
        updateLedIndicator();

        broadcastStatus();

        Serial.println("SYSTEM ARMED");
      }

        // DISARM

      else if (command == "DISARM") {

        armed = false;

        alarmTriggered = false;
        buzzerMuted = false;
        manualBuzzerActive = false;

        resetPirState();

        if (!prefs.putBool("armed", false)) {
          Serial.println(
                  "[NVS] WARNING: Failed to save disarmed state"
          );
        }

        updateBuzzer();
        updateLedIndicator();

        broadcastStatus();

        Serial.println("SYSTEM DISARMED");
      }

        // SILENCE

      else if (command == "SILENCE") {

        buzzerMuted = true;

        alarmTriggered = false;
        manualBuzzerActive = false;

        updateBuzzer();
        updateLedIndicator();

        sendAuthenticated(
                "{\"event\":\"buzzer_silenced\"}"
        );

        broadcastStatus();

        Serial.println("ALARM SILENCED");
      }

        // BUZZER ON

      else if (command == "BUZZER_ON") {

        manualTuneId = alarmTuneId;

        manualBuzzerActive = true;

        updateBuzzer();

        sendAuthenticated(
                "{\"event\":\"buzzer_on\"}"
        );

        broadcastStatus();
      }

        // BUZZER OFF

      else if (command == "BUZZER_OFF") {

        manualBuzzerActive = false;

        updateBuzzer();

        sendAuthenticated(
                "{\"event\":\"buzzer_off\"}"
        );

        broadcastStatus();
      }

        // SET ALARM TUNE

      else if (command.startsWith("SET_ALARM_TUNE:")) {

        uint8_t tuneId;

        String arg = command.substring(15);

        arg.trim();

        if (parseTuneId(arg, tuneId)) {

          alarmTuneId = tuneId;

          bool saved = prefs.putString(
                  "alarm_tune",
                  arg
          );

          if (!saved) {
            Serial.println(
                    "[NVS] Failed to save alarm tune"
            );
          }

          if (manualBuzzerActive) {
            manualTuneId = tuneId;
          }

          updateBuzzer();

          sendAuthenticated(
                  "{\"event\":\"alarm_tune_set\"}"
          );

        } else {

          webSocket.sendTXT(
                  num,
                  "{\"event\":\"error\",\"message\":\"Invalid tune\"}"
          );
        }
      }

        // PLAY TUNE

      else if (command.startsWith("PLAY_TUNE:")) {

        uint8_t tuneId;

        String arg = command.substring(10);

        arg.trim();

        if (parseTuneId(arg, tuneId)) {

          startBuzzerTune(tuneId);

          updateBuzzer();

          sendAuthenticated(
                  "{\"event\":\"tune_started\"}"
          );

          broadcastStatus();

        } else {

          webSocket.sendTXT(
                  num,
                  "{\"event\":\"error\",\"message\":\"Invalid tune\"}"
          );
        }
      }

        // STOP TUNE

      else if (command == "STOP_TUNE") {

        manualBuzzerActive = false;

        updateBuzzer();

        sendAuthenticated(
                "{\"event\":\"tune_stopped\"}"
        );

        broadcastStatus();
      }

        // AUTO BUZZER ON

      else if (command == "AUTO_BUZZER_ON") {

        autoBuzzerEnabled = true;

        prefs.putBool("auto_buzzer", true);

        updateBuzzer();

        sendAuthenticated(
                "{\"event\":\"auto_buzzer_on\"}"
        );

        broadcastStatus();
      }

        // AUTO BUZZER OFF

      else if (command == "AUTO_BUZZER_OFF") {

        autoBuzzerEnabled = false;

        prefs.putBool("auto_buzzer", false);

        updateBuzzer();

        sendAuthenticated(
                "{\"event\":\"auto_buzzer_off\"}"
        );

        broadcastStatus();
      }

        // STATUS

      else if (command == "STATUS") {

        broadcastStatus();
      }

        // UNKNOWN COMMAND

      else {

        webSocket.sendTXT(
                num,
                "{\"event\":\"error\",\"message\":\"Unknown command\"}"
        );
      }

      break;
    }

    default:
      break;
  }
}

// ==========================================================
// NETWORK SERVICES
// ==========================================================

void startNetworkServices() {

  if (!networkServicesStarted) {

    webSocket.begin();

    webSocket.onEvent(handleWebSocketEvent);

    networkServicesStarted = true;

    Serial.println(
            "[NETWORK] WebSocket started on port 81"
    );
  }

  if (!udpStarted) {

    if (udp.begin(UDP_PORT)) {

      udpStarted = true;

      Serial.println(
              "[NETWORK] UDP discovery started on port 4210"
      );

    } else {

      Serial.println(
              "[NETWORK] UDP initialization failed"
      );
    }
  }
}

// ==========================================================
// UDP DISCOVERY
// ==========================================================

void handleUdpDiscovery() {

  if (!udpStarted) return;

  int packetSize = udp.parsePacket();

  if (packetSize <= 0) return;

  char buffer[257];

  int len = udp.read(buffer, 256);

  if (len <= 0) return;

  buffer[len] = '\0';

  String msg = String(buffer);

  if (msg.indexOf("DISCOVER_ESP32_ALARM") >= 0) {

    IPAddress deviceIP;
    IPAddress remoteIP = udp.remoteIP();
    IPAddress apIP = WiFi.softAPIP();

    // Reply with the address belonging to the interface the phone used.
    // Otherwise a phone connected directly to the ESP32 AP could receive
    // the router-side IP and fail to open the WebSocket.
    bool requestCameFromSetupAP =
            remoteIP[0] == apIP[0] &&
            remoteIP[1] == apIP[1] &&
            remoteIP[2] == apIP[2];

    if (requestCameFromSetupAP || WiFi.status() != WL_CONNECTED) {
      deviceIP = apIP;
    } else {
      deviceIP = WiFi.localIP();
    }

    String reply =
            "ESP32_ALARM_DISCOVERY:" +
                    deviceIP.toString() +
                    ":" +
                    String(WS_PORT);

    if (udp.beginPacket(
            udp.remoteIP(),
            udp.remotePort()
    )) {

      udp.print(reply);

      udp.endPacket();

      Serial.println(
              "[UDP] Discovery response sent"
      );
    }
  }
}

// ==========================================================
// CONFIGURATION PORTAL
// ==========================================================

void handlePortalRoot() {

  String html = R"rawliteral(
<!DOCTYPE html>
<html dir="rtl" lang="ar">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>ESP32 Alarm Setup</title>
<style>
body {
  font-family:Arial;
  background:#0F172A;
  color:white;
  padding:20px;
  text-align:center;
}
.card {
  background:#1E293B;
  padding:24px;
  border-radius:18px;
  max-width:400px;
  margin:auto;
}
input {
  box-sizing:border-box;
  width:100%;
  padding:13px;
  margin:10px 0;
  border-radius:9px;
  border:1px solid #475569;
  background:#0F172A;
  color:white;
}
button {
  width:100%;
  padding:14px;
  background:#38BDF8;
  border:0;
  border-radius:9px;
  font-weight:bold;
}
</style>
</head>
<body>
<div class="card">
<h2>إعدادات ESP32 Alarm</h2>
<form action="/save" method="POST">
<label>WiFi SSID</label>
<input type="text" name="ssid" required maxlength="32">
<label>WiFi Password</label>
<input type="password" name="pass" maxlength="63">
<label>Application Token</label>
<input type="text" name="token" required minlength="1" maxlength="128" value="ahmadsaleh" autocomplete="off">
<button type="submit">حفظ وإعادة التشغيل</button>
</form>
</div>
</body>
</html>
)rawliteral";

  portalServer.send(
          200,
          "text/html; charset=utf-8",
          html
  );
}

// ==========================================================
// SAVE PORTAL SETTINGS
// ==========================================================

void handlePortalSave() {

  if (!portalServer.hasArg("ssid") ||
          !portalServer.hasArg("token")) {

    portalServer.send(
            400,
            "text/plain",
            "Missing Arguments"
    );

    return;
  }

  String newSsid = portalServer.arg("ssid");
  String newPass = portalServer.arg("pass");
  String newToken = portalServer.arg("token");

  newSsid.trim();
  newToken.trim();

  if (newSsid.length() == 0 ||
          newSsid.length() > 32 ||
          newPass.length() > 63 ||
          newToken.length() == 0 ||
          newToken.length() > 128) {

    portalServer.send(
            400,
            "text/plain",
            "Invalid settings"
    );

    return;
  }

  bool a = prefs.putString(
          "wifi_ssid",
          newSsid
  ) > 0;

  bool b = prefs.putString(
          "wifi_pass",
          newPass
  ) > 0;

  bool c = prefs.putString(
          "app_token",
          newToken
  ) > 0;

  if (!a || !b || !c) {

    portalServer.send(
            500,
            "text/plain",
            "Settings save failed"
    );

    return;
  }

  portalServer.send(
          200,
          "text/html",
          "<html dir='rtl'><body style='text-align:center;background:#0F172A;color:white;padding:40px'><h2>تم حفظ البيانات بنجاح</h2><p>جاري إعادة تشغيل الجهاز...</p></body></html>"
  );

  scheduleRestart();
}

// ==========================================================
// ACCESS POINT - ALWAYS AVAILABLE ALONGSIDE ROUTER STA
// ==========================================================

void startAccessPoint() {

  if (apStarted) return;

  uint32_t now = millis();

  if (lastAPAttempt != 0 &&
      now - lastAPAttempt < WIFI_AP_RETRY_INTERVAL_MS) {
    return;
  }

  lastAPAttempt = now;

  // AP+STA is intentional: the setup network must remain available
  // while the ESP32 connects/reconnects to the configured router.
  WiFi.mode(WIFI_AP_STA);
  WiFi.setSleep(false);

  bool success = WiFi.softAP(AP_SSID, AP_PASS);

  if (!success) {
    Serial.println("[AP] Failed to start access point; will retry");
    return;
  }

  apStarted = true;

  Serial.println();
  Serial.println("[AP] CONFIGURATION NETWORK ACTIVE");
  Serial.print("[AP] SSID: ");
  Serial.println(AP_SSID);
  Serial.print("[AP] IP: ");
  Serial.println(WiFi.softAPIP());

  if (!portalStarted) {

    portalServer.on("/", HTTP_GET, handlePortalRoot);
    portalServer.on("/save", HTTP_POST, handlePortalSave);
    portalServer.begin();
    portalStarted = true;

    Serial.println("[AP] Configuration portal started on port 80");
  }
}

// ==========================================================
// WIFI MANAGEMENT - NON-BLOCKING, LONG-OUTAGE RECOVERY
// ==========================================================

void beginConfiguredWiFiConnection() {

  if (wifiSsid.length() == 0) return;

  // AP+STA mode and auto-reconnect are configured once during setup.
  // Do not reconfigure the Wi-Fi mode while recovering the STA link.
  Serial.printf("[WIFI] Starting connection to: %s\n", wifiSsid.c_str());

  // This function is called only when no previous attempt is active,
  // or after the previous attempt was explicitly aborted and given time
  // to settle. This prevents: "sta is connecting, cannot set config".
  WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());

  wifiAttemptStartedAt = millis();
  wifiAttemptInProgress = true;
  wifiRecoveryDisconnectIssued = false;
}

void maintainWiFi() {

  uint32_t now = millis();

  // The ESP32 setup AP is persistent. A failed STA connection must never
  // disable the local network or the configuration portal.
  if (!apStarted) {
    startAccessPoint();
  }

  if (wifiSsid.length() == 0) {
    return;
  }

  wl_status_t status = WiFi.status();

  if (status == WL_CONNECTED) {

    if (!wifiEverConnected) {
      wifiEverConnected = true;
      Serial.println("[WIFI] ROUTER CONNECTED");
      Serial.print("[WIFI] Router IP: ");
      Serial.println(WiFi.localIP());
      Serial.print("[WIFI] Setup AP IP: ");
      Serial.println(WiFi.softAPIP());
    }

    wifiAttemptInProgress = false;
    wifiRecoveryDisconnectIssued = false;
    wifiNextRetryAt = 0;
    return;
  }

  if (wifiEverConnected) {
    wifiEverConnected = false;

    // Disable any residual STA reconnect attempt before scheduling our own.
    // Auto-reconnect is disabled in setup(), so only this state machine
    // controls when WiFi.begin() is called.
    WiFi.disconnect(false, false);

    wifiAttemptInProgress = false;
    wifiRecoveryDisconnectIssued = true;
    wifiNextRetryAt = now + WIFI_RETRY_DELAY_MS;

    Serial.println("[WIFI] Router connection lost; setup AP remains active");
    Serial.println("[WIFI] STA retry scheduled");
    return;
  }

  // First attempt is started in setup(). While the driver reports an
  // ongoing attempt, do not call begin()/reconnect() again.
  if (wifiAttemptInProgress) {

    if (now - wifiAttemptStartedAt < WIFI_CONNECT_TIMEOUT_MS) {
      return;
    }

    // The station has exceeded its connection window. Abort exactly once,
    // preserve the AP, then wait before applying credentials again.
    if (!wifiRecoveryDisconnectIssued) {

      Serial.println("[WIFI] Connection attempt timed out; resetting STA only");

      WiFi.disconnect(false, false); // keep radio/AP on; do not erase credentials
      wifiRecoveryDisconnectIssued = true;
      wifiAttemptInProgress = false;
      wifiNextRetryAt = now + WIFI_RETRY_DELAY_MS;
      return;
    }
  }

  // millis() wrap-safe deadline check.
  if (wifiNextRetryAt != 0 && (int32_t)(now - wifiNextRetryAt) < 0) {
    return;
  }

  // Retry forever, but only one attempt at a time. The AP remains active.
  wifiNextRetryAt = 0;
  beginConfiguredWiFiConnection();
}

// ==========================================================
// PHYSICAL BUTTON
// ==========================================================

bool buttonRawState = false;
bool buttonStableState = false;
bool buttonResetTriggered = false;

uint32_t buttonLastChange = 0;
uint32_t buttonPressStart = 0;

void checkPhysicalButton() {

  uint32_t now = millis();

  bool rawPressed =
          digitalRead(BUTTON_PIN) == LOW;

  if (rawPressed != buttonRawState) {

    buttonRawState = rawPressed;

    buttonLastChange = now;
  }

  if (now - buttonLastChange < BUTTON_DEBOUNCE_MS) {
    return;
  }

  if (buttonStableState != buttonRawState) {

    buttonStableState = buttonRawState;

    if (buttonStableState) {

      buttonPressStart = now;

      buttonResetTriggered = false;

    } else {

      buttonPressStart = 0;

      buttonResetTriggered = false;
    }
  }

  if (buttonStableState &&
          !buttonResetTriggered &&
          now - buttonPressStart >= BUTTON_LONG_PRESS_MS) {

    buttonResetTriggered = true;

    Serial.println(
            "[RESET] Clearing WiFi and token settings"
    );

    stopBuzzerEngine();

    prefs.remove("wifi_ssid");
    prefs.remove("wifi_pass");
    prefs.remove("app_token");

    scheduleRestart();
  }
}

// ==========================================================
// SYSTEM HEALTH
// ==========================================================

void checkSystemHealth() {

  uint32_t now = millis();

  if (now - lastMemoryCheck < MEMORY_CHECK_INTERVAL_MS) {
    return;
  }

  lastMemoryCheck = now;

  uint32_t freeHeap = ESP.getFreeHeap();

  uint32_t minimumHeap = ESP.getMinFreeHeap();

  Serial.println();
  Serial.println(
          "========== SYSTEM HEALTH =========="
  );

  Serial.printf(
          "Free Heap: %u bytes\n",
          freeHeap
  );

  Serial.printf(
          "Minimum Heap: %u bytes\n",
          minimumHeap
  );

  Serial.printf(
          "WiFi Status: %d\n",
          WiFi.status()
  );

  Serial.printf(
          "PIR State: %d\n",
          (int)pirState
  );

  Serial.printf(
          "Alarm: %s\n",
          alarmTriggered ? "ACTIVE" : "INACTIVE"
  );

  Serial.printf(
          "Armed: %s\n",
          armed ? "YES" : "NO"
  );

  uint8_t count = 0;

  for (uint8_t i = 0; i < MAX_CLIENTS; i++) {

    if (clientAuthenticated[i]) {
      count++;
    }
  }

  Serial.printf(
          "Authenticated Clients: %u\n",
          count
  );

  if (freeHeap < 20000UL) {
    Serial.println("[WARNING] LOW MEMORY");
  }

  Serial.println(
          "==================================="
  );
}

// ==========================================================
// SETUP
// ==========================================================

void setup() {

  Serial.begin(115200);

  delay(300);

  Serial.println();

  Serial.println(
          "===================================="
  );

  Serial.println(
          "ESP32 SECURE ALARM SYSTEM V6.2"
  );

  Serial.println(
          "TONE NOTE FIX + LEDC COMPATIBILITY"
  );

  Serial.println(
          "===================================="
  );

  // HARDWARE

  pinMode(BUZZER_PIN, OUTPUT);

  digitalWrite(BUZZER_PIN, LOW);

  initBuzzerPWM();

  buzzerStop();

  pinMode(
          PIR_PIN,
          INPUT_PULLDOWN
  );

  pinMode(LED_PIN, OUTPUT);

  digitalWrite(LED_PIN, LOW);

  pinMode(
          BUTTON_PIN,
          INPUT_PULLUP
  );

  // PREFERENCES

  if (!prefs.begin("esp32alarm", false)) {

    Serial.println(
            "[FATAL] Preferences initialization failed"
    );

    while (true) {

      setLed(!ledState);

      delay(500);
    }
  }

  wifiSsid = prefs.getString(
          "wifi_ssid",
          ""
  );

  wifiPass = prefs.getString(
          "wifi_pass",
          ""
  );

  appToken = prefs.getString(
          "app_token",
          DEFAULT_TOKEN
  );

  armed = prefs.getBool(
          "armed",
          false
  );

  autoBuzzerEnabled = prefs.getBool(
          "auto_buzzer",
          true
  );

  String savedTune = prefs.getString(
          "alarm_tune",
          "ALARM"
  );

  if (!parseTuneId(savedTune, alarmTuneId)) {
    alarmTuneId = TUNE_ALARM;
  }

  bootId = String(
          ESP.getEfuseMac(),
          HEX
  );

  // PIR INITIALIZATION

  pirStartupTime = millis();

  lastPirSampleAt = pirStartupTime;

  pirState = PIR_WARMUP;

  pirLowTimerActive = false;
  pirHighTimerActive = false;

  // WIFI INITIALIZATION
  // Always start AP+STA so the ESP32 setup network remains reachable
  // while the router is unavailable and while STA reconnects.

  WiFi.persistent(false);
  // Reconnection is managed by maintainWiFi(); disabling the driver's
  // independent retry loop prevents it racing with WiFi.begin().
  WiFi.setAutoReconnect(false);
  WiFi.setSleep(false);
  WiFi.mode(WIFI_AP_STA);

  startAccessPoint();

  if (wifiSsid.length() > 0) {

    Serial.printf("[WIFI] Saved router: %s\n", wifiSsid.c_str());
    beginConfiguredWiFiConnection();

  } else {

    Serial.println("[WIFI] No saved router credentials; setup AP only");
  }

  // NETWORK SERVICES

  startNetworkServices();

  // INITIAL STATUS

  stopBuzzerEngine();

  updateLedIndicator();

  Serial.println();

  Serial.println(
          "===================================="
  );

  Serial.println(
          "SYSTEM INITIALIZED"
  );

  Serial.println("WebSocket: 81");
  Serial.println("UDP: 4210");
  Serial.println("Portal: 80");

  Serial.println(
          "PIR warmup: 60 seconds"
  );

  Serial.println(
          armed ? "SYSTEM RESTORED: ARMED" :
                  "SYSTEM RESTORED: DISARMED"
  );

  Serial.println(
          "===================================="
  );
}

// ==========================================================
// MAIN LOOP
// ==========================================================

void loop() {

  checkPhysicalButton();

  maintainWiFi();

  if (portalStarted) {
    portalServer.handleClient();
  }

  if (networkServicesStarted) {
    webSocket.loop();
  }

  if (udpStarted) {
    handleUdpDiscovery();
  }

  checkMotionSensor();

  updateBuzzer();

  updateLedIndicator();

  checkSystemHealth();

  checkScheduledRestart();

  delay(2);
}