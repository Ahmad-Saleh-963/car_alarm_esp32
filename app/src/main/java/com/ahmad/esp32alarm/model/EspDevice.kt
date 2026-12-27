package com.ahmad.esp32alarm.model

enum class SensorType(
    val id: String,
    val displayName: String,
    val description: String,
    val iconName: String
) {
    MOTION_THERMAL(
        id = "MOTION_THERMAL",
        displayName = "حساس حركة حراري (PIR HC-SR501)",
        description = "يكشف الحركة عبر الأشعة تحت الحمراء للبصمة الحرارية (مطابق تماماً للصورة)",
        iconName = "PIR"
    ),
    VIBRATION(
        id = "VIBRATION",
        displayName = "حساس اهتزاز وصدمات (SW-420)",
        description = "يكشف الطرقات، الصدمات والاهتزازات الفيزيائية للجسم المحمي",
        iconName = "VIB"
    ),
    DUAL_MOTION_VIBRATION(
        id = "DUAL_MOTION_VIBRATION",
        displayName = "نظام أمني مزدوج (حركة + اهتزاز)",
        description = "تكامل تام ومزدوج بين حساس الحركة وحساس الاهتزاز لأعلى مستوى أمان",
        iconName = "DUAL"
    ),
    MOTION_LIGHT(
        id = "MOTION_LIGHT",
        displayName = "حساس حركة مع ضوء",
        description = "يكشف الحركة ويقوم بتشغيل الإضاءة تلقائياً في الظلام",
        iconName = "LIGHT"
    ),
    MOTION_GENERAL(
        id = "MOTION_GENERAL",
        displayName = "حساس حركة عام (رادار)",
        description = "حساس رادار ميكروويفي أو رصد حركة اعتيادي",
        iconName = "RADAR"
    );

    companion object {
        fun fromId(id: String?): SensorType {
            if (id == null) return MOTION_THERMAL
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: MOTION_THERMAL
        }
    }
}

data class SensorPinWiring(
    val pinLabel: String,
    val espPin: String,
    val wireHexColor: Long,
    val description: String
)

data class SensorWiringInfo(
    val sensorModel: String,
    val overview: String,
    val imageUrl: String,
    val pins: List<SensorPinWiring>,
    val notes: List<String>,
    val esp32CodeSnippet: String
)

fun SensorType.getWiringInfo(): SensorWiringInfo {
    return when (this) {
        SensorType.MOTION_THERMAL -> SensorWiringInfo(
            sensorModel = "HC-SR501 PIR Motion Sensor (حساس الحركة بالأشعة تحت الحمراء)",
            overview = "حساس الحركة الحراري المرئي أسفل البوردة في الصورة. يعمل على كشف حركة الأشخاص أو الكائنات عبر تغير البصمة الحرارية، ويقوم بتشغيل الزمور المرئي بأعلى اليمين وإرسال إشعار فوري للهاتف.",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c2/PIR_sensor.jpg/640px-PIR_sensor.jpg",
            pins = listOf(
                SensorPinWiring("VCC / V+", "ESP32 5V (طرف VU / 5V)", 0xFFEF4444, "التغذية الموجبة لـ PIR (5 فولت)"),
                SensorPinWiring("OUT / SIG", "ESP32 G13 (دبوس 13)", 0xFF22C55E, "إشارة خروج كشف الحركة (تصبح HIGH عند الحركة)"),
                SensorPinWiring("GND", "ESP32 GND (الأرضي)", 0xFF1E293B, "الطرف السالب الأرضي المشترك"),
                SensorPinWiring("Buzzer (+)", "ESP32 G21 (دبوس 21)", 0xFF3B82F6, "الطرف الموجب للزمور الصوتي (الموجود بالصورة)"),
                SensorPinWiring("Buzzer (-)", "ESP32 GND (الأرضي)", 0xFF64748B, "الطرف السالب للزمور الصوتي")
            ),
            notes = listOf(
                "توصيل الحساس: VCC بـ 5V/VU، GND بـ GND، ومخرج OUT بـ G13 (المطبوع على لوحة ESP32).",
                "توصيل الزمور (Buzzer): الطرف الموجب بـ G21 (دبوس 21) والطرف السالب بـ GND.",
                "ضبط المقاومات المتغيرة على الحساس: توجد مقاومتان برتقاليتان لضبط الحساسية (Sensitivity) وزمن التأخير (Time Delay).",
                "التحكم التفاعلي المباشر: يمكنك تحويل نظام الاستشعار بالكامل من شاشة التطبيق مباشرة وفي أي وقت!"
            ),
            esp32CodeSnippet = """
/*
  ===================================================================
  كود ESP32 الشامل والمحدث - الدعم التلقائي والتبديل المباشر بين الأنظمة
  الحساسات: PIR على G13 + اهتزاز SW-420 على G14 + الزمور على G21
  ===================================================================
*/

#include <WiFi.h>
#include <WebSocketsServer.h>

#define PIR_PIN 13       // حساس الحركة الحراري
#define VIB_PIN 14       // حساس الاهتزاز والصدمات
#define BUZZER_PIN 21    // الزمور الصوتي

const char* ssid = "YOUR_WIFI_SSID";
const char* password = "YOUR_WIFI_PASSWORD";
const char* AUTH_TOKEN = "123456";

WebSocketsServer webSocket = WebSocketsServer(81);
bool isArmed = true;
int sensorMode = 0; // 0: PIR ONLY, 1: VIB ONLY, 2: DUAL

void webSocketEvent(uint8_t num, WStype_t type, uint8_t * payload, size_t length) {
  if (type == WStype_TEXT) {
    String text = String((char*)payload);
    if (text.startsWith("AUTH ")) {
      if (text.substring(5) == AUTH_TOKEN) {
        webSocket.sendTXT(num, "AUTH_OK");
      } else {
        webSocket.sendTXT(num, "AUTH_FAIL");
      }
    } else if (text == "ARM") {
      isArmed = true;
      webSocket.sendTXT(num, "ARMED");
    } else if (text == "DISARM") {
      isArmed = false;
      digitalWrite(BUZZER_PIN, LOW);
      webSocket.sendTXT(num, "DISARMED");
    } else if (text.startsWith("SET_SENSOR_MODE:")) {
      String mode = text.substring(16);
      if (mode == "MOTION_THERMAL") sensorMode = 0;
      else if (mode == "VIBRATION") sensorMode = 1;
      else sensorMode = 2;
      
      digitalWrite(BUZZER_PIN, HIGH); delay(80); digitalWrite(BUZZER_PIN, LOW);
      webSocket.sendTXT(num, "SENSOR_MODE_CONFIRMED:" + mode);
    }
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);
  pinMode(VIB_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);

  WiFi.begin(ssid, password);
  while (WiFi.status() != WL_CONNECTED) delay(500);
  
  webSocket.begin();
  webSocket.onEvent(webSocketEvent);
  Serial.println("PIR Motion System Ready!");
}

void loop() {
  webSocket.loop();
  if (isArmed) {
    bool motion = (digitalRead(PIR_PIN) == HIGH);
    bool vibration = (digitalRead(VIB_PIN) == HIGH);
    bool alarm = (sensorMode == 0) ? motion : ((sensorMode == 1) ? vibration : (motion || vibration));
    
    if (alarm) {
      digitalWrite(BUZZER_PIN, HIGH);
      webSocket.broadcastTXT("ALARM:MOTION_DETECTED");
    } else {
      digitalWrite(BUZZER_PIN, LOW);
    }
  }
  delay(30);
}
            """.trimIndent()
        )

        SensorType.VIBRATION -> SensorWiringInfo(
            sensorModel = "SW-420 Vibration Sensor Module (حساس الاهتزاز والصدمات)",
            overview = "حساس اهتزاز عالي الدقة لكشف الطرقات، الصدمات الفيزيائية ومحاولات الكسر أو التحريك. يتم توصيله ببوردة ESP32 والزمور المرئي بالصورة لتفعيل الإنذار الفوري.",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a2/Light_dependent_resistor_LDR.jpg/640px-Light_dependent_resistor_LDR.jpg",
            pins = listOf(
                SensorPinWiring("VCC / V+", "ESP32 3.3V أو 5V", 0xFFEF4444, "تغذية الحساس بالفولتية الموجبة"),
                SensorPinWiring("DO / SIG", "ESP32 G14 (دبوس 14)", 0xFFF59E0B, "إشارة خروج كشف الاهتزاز والصدمات"),
                SensorPinWiring("GND", "ESP32 GND (الأرضي)", 0xFF1E293B, "الطرف الأرضي السالب المشترك"),
                SensorPinWiring("Buzzer (+)", "ESP32 G21 (دبوس 21)", 0xFF3B82F6, "الطرف الموجب للزمور الصوتي"),
                SensorPinWiring("Buzzer (-)", "ESP32 GND (الأرضي)", 0xFF64748B, "الطرف السالب للزمور الصوتي")
            ),
            notes = listOf(
                "توصيل الحساس: VCC بـ 3.3V أو 5V، GND بـ GND، ومخرج DO بـ G14.",
                "توصيل الزمور: الموجب بـ G21 والسالب بـ GND.",
                "ضبط الحساسية: يتم إدارة المقاومة المتغيرة (Potentiometer) على موديل SW-420 لضبط درجة الاستجابة للضرابيات والاهتزازات.",
                "التحكم التفاعلي المباشر: يمكنك تحويل نظام الاستشعار بالكامل من شاشة التطبيق مباشرة وفي أي وقت!"
            ),
            esp32CodeSnippet = """
/*
  ======================================================
  كود ESP32 الاحترافي - حساس الاهتزاز SW-420 + الزمور
  ======================================================
*/

#include <WiFi.h>
#include <WebSocketsServer.h>

#define PIR_PIN 13       // حساس الحركة
#define VIB_PIN 14       // حساس الاهتزاز
#define BUZZER_PIN 21    // الزمور الصوتي

const char* ssid = "YOUR_WIFI_SSID";
const char* password = "YOUR_WIFI_PASSWORD";
const char* AUTH_TOKEN = "123456";

WebSocketsServer webSocket = WebSocketsServer(81);
bool isArmed = true;
int sensorMode = 1; // 0: PIR ONLY, 1: VIB ONLY, 2: DUAL

void webSocketEvent(uint8_t num, WStype_t type, uint8_t * payload, size_t length) {
  if (type == WStype_TEXT) {
    String text = String((char*)payload);
    if (text.startsWith("AUTH ")) {
      if (text.substring(5) == AUTH_TOKEN) {
        webSocket.sendTXT(num, "AUTH_OK");
      } else {
        webSocket.sendTXT(num, "AUTH_FAIL");
      }
    } else if (text == "ARM") {
      isArmed = true;
      webSocket.sendTXT(num, "ARMED");
    } else if (text == "DISARM") {
      isArmed = false;
      digitalWrite(BUZZER_PIN, LOW);
      webSocket.sendTXT(num, "DISARMED");
    } else if (text.startsWith("SET_SENSOR_MODE:")) {
      String mode = text.substring(16);
      if (mode == "MOTION_THERMAL") sensorMode = 0;
      else if (mode == "VIBRATION") sensorMode = 1;
      else sensorMode = 2;
      
      digitalWrite(BUZZER_PIN, HIGH); delay(80); digitalWrite(BUZZER_PIN, LOW);
      webSocket.sendTXT(num, "SENSOR_MODE_CONFIRMED:" + mode);
    }
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);
  pinMode(VIB_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);

  WiFi.begin(ssid, password);
  while (WiFi.status() != WL_CONNECTED) delay(500);
  
  webSocket.begin();
  webSocket.onEvent(webSocketEvent);
  Serial.println("Vibration System Ready!");
}

void loop() {
  webSocket.loop();
  if (isArmed) {
    bool motion = (digitalRead(PIR_PIN) == HIGH);
    bool vibration = (digitalRead(VIB_PIN) == HIGH);
    bool alarm = (sensorMode == 0) ? motion : ((sensorMode == 1) ? vibration : (motion || vibration));
    
    if (alarm) {
      digitalWrite(BUZZER_PIN, HIGH);
      webSocket.broadcastTXT("ALARM:VIBRATION_DETECTED");
    } else {
      digitalWrite(BUZZER_PIN, LOW);
    }
  }
  delay(30);
}
            """.trimIndent()
        )

        SensorType.DUAL_MOTION_VIBRATION -> SensorWiringInfo(
            sensorModel = "نظام التثبيت المزدوج (HC-SR501 PIR + SW-420 Vibration)",
            overview = "أعلى درجات الحماية والتكامل: يدمج حساس الحركة الحراري (PIR) مع حساس الاهتزاز والصدمات (SW-420) على بوردة ESP32 واحدة. أي استشعار لحركة أو اهتزاز سيطلق الزمور على G21 فوراً وينبه هاتفك بنفس بروتوكول النظام الحالي دون أي تعديل.",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c2/PIR_sensor.jpg/640px-PIR_sensor.jpg",
            pins = listOf(
                SensorPinWiring("PIR VCC", "ESP32 5V (طرف VU)", 0xFFEF4444, "تغذية حساس الحركة PIR (5V)"),
                SensorPinWiring("PIR OUT", "ESP32 G13 (دبوس 13)", 0xFF22C55E, "إشارة خروج كشف الحركة"),
                SensorPinWiring("VIB VCC", "ESP32 3.3V / 5V", 0xFFEF4444, "تغذية حساس الاهتزاز SW-420"),
                SensorPinWiring("VIB DO", "ESP32 G14 (دبوس 14)", 0xFFF59E0B, "إشارة خروج كشف الاهتزاز"),
                SensorPinWiring("GND (مشترك)", "ESP32 GND (الأرضي)", 0xFF1E293B, "الطرف السالب المشترك للحساسين والزمور"),
                SensorPinWiring("Buzzer (+)", "ESP32 G21 (دبوس 21)", 0xFF3B82F6, "الطرف الموجب للزمور الصوتي المرئي بالصورة"),
                SensorPinWiring("Buzzer (-)", "ESP32 GND (الأرضي)", 0xFF64748B, "الطرف السالب للزمور الصوتي")
            ),
            notes = listOf(
                "توصيل PIR: VCC بـ 5V، GND بـ GND، و OUT بـ G13.",
                "توصيل الاهتزاز: VCC بـ 3.3V/5V، GND بـ GND، و DO بـ G14.",
                "توصيل الزمور: الموجب بـ G21 والسالب بـ GND.",
                "التكامل التام والتحكم التفاعلي: يعمل الحساسان بمرونة عالية، ويمكنك تغيير النظام النشط من التطبيق مباشرة وفي أي وقت!"
            ),
            esp32CodeSnippet = """
/*
  ===================================================================
  كود ESP32 الشامل - النظام المزدوج (حركة PIR على G13 + اهتزاز SW-420 على G14)
  دعم التبديل المباشر بين الأنظمة من شاشة التطبيق
  ===================================================================
*/

#include <WiFi.h>
#include <WebSocketsServer.h>

#define PIR_PIN 13       // حساس الحركة الحراري (PIR)
#define VIB_PIN 14       // حساس الاهتزاز والصدمات (SW-420)
#define BUZZER_PIN 21    // الزمور الصوتي

const char* ssid = "YOUR_WIFI_SSID";
const char* password = "YOUR_WIFI_PASSWORD";
const char* AUTH_TOKEN = "123456";

WebSocketsServer webSocket = WebSocketsServer(81);
bool isArmed = true;
int sensorMode = 2; // 0: PIR ONLY, 1: VIB ONLY, 2: DUAL

void webSocketEvent(uint8_t num, WStype_t type, uint8_t * payload, size_t length) {
  if (type == WStype_TEXT) {
    String text = String((char*)payload);
    if (text.startsWith("AUTH ")) {
      if (text.substring(5) == AUTH_TOKEN) {
        webSocket.sendTXT(num, "AUTH_OK");
      } else {
        webSocket.sendTXT(num, "AUTH_FAIL");
      }
    } else if (text == "ARM") {
      isArmed = true;
      webSocket.sendTXT(num, "ARMED");
    } else if (text == "DISARM") {
      isArmed = false;
      digitalWrite(BUZZER_PIN, LOW);
      webSocket.sendTXT(num, "DISARMED");
    } else if (text.startsWith("SET_SENSOR_MODE:")) {
      String mode = text.substring(16);
      if (mode == "MOTION_THERMAL") sensorMode = 0;
      else if (mode == "VIBRATION") sensorMode = 1;
      else sensorMode = 2;
      
      digitalWrite(BUZZER_PIN, HIGH); delay(80); digitalWrite(BUZZER_PIN, LOW);
      webSocket.sendTXT(num, "SENSOR_MODE_CONFIRMED:" + mode);
    }
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);
  pinMode(VIB_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);

  WiFi.begin(ssid, password);
  while (WiFi.status() != WL_CONNECTED) delay(500);
  
  webSocket.begin();
  webSocket.onEvent(webSocketEvent);
  Serial.println("Dual Motion & Vibration System Online!");
}

void loop() {
  webSocket.loop();
  
  if (isArmed) {
    bool motion = (digitalRead(PIR_PIN) == HIGH);
    bool vibration = (digitalRead(VIB_PIN) == HIGH);
    bool alarm = false;

    if (sensorMode == 0) alarm = motion;
    else if (sensorMode == 1) alarm = vibration;
    else alarm = (motion || vibration);

    if (alarm) {
      digitalWrite(BUZZER_PIN, HIGH);
      if (motion && vibration) webSocket.broadcastTXT("ALARM:DUAL_TRIGGERED");
      else if (motion) webSocket.broadcastTXT("ALARM:MOTION_DETECTED");
      else webSocket.broadcastTXT("ALARM:VIBRATION_DETECTED");
    } else {
      digitalWrite(BUZZER_PIN, LOW);
    }
  }
  delay(30);
}
            """.trimIndent()
        )

        SensorType.MOTION_LIGHT -> SensorWiringInfo(
            sensorModel = "PIR + LDR Light Control Module",
            overview = "حساس حركة ذكي مدعوم بخلية ضوئية لإنارة المكان وتنبيه الهاتف.",
            imageUrl = "",
            pins = listOf(
                SensorPinWiring("VCC", "ESP32 5V", 0xFFEF4444, "تغذية الحساس الموجبة"),
                SensorPinWiring("OUT", "ESP32 G13", 0xFFEAB308, "إشارة كشف الحركة"),
                SensorPinWiring("RELAY", "ESP32 G21", 0xFF3B82F6, "مخرج التحكم بمرحل الضوء والزمور"),
                SensorPinWiring("GND", "ESP32 GND", 0xFF1E293B, "الطرف الأرضي السالب")
            ),
            notes = listOf(
                "الحساس يعمل تلقائياً في ظروف الإضاءة المنخفضة."
            ),
            esp32CodeSnippet = """
#define PIR_PIN 13
#define RELAY_PIN 21
void setup() {
  pinMode(PIR_PIN, INPUT);
  pinMode(RELAY_PIN, OUTPUT);
}
void loop() {
  digitalWrite(RELAY_PIN, digitalRead(PIR_PIN));
}
            """.trimIndent()
        )

        SensorType.MOTION_GENERAL -> SensorWiringInfo(
            sensorModel = "RCWL-0516 Microwave Radar Sensor",
            overview = "حساس رادار ميكروويفي باختراق عالي للجدران وتغطية 360 درجة.",
            imageUrl = "",
            pins = listOf(
                SensorPinWiring("VIN", "ESP32 5V / 3.3V", 0xFFEF4444, "تغذية الرادار"),
                SensorPinWiring("OUT", "ESP32 G13", 0xFF22C55E, "إشارة الحركة"),
                SensorPinWiring("GND", "ESP32 GND", 0xFF1E293B, "الطرف الأرضي")
            ),
            notes = listOf(
                "يمتاز بتغطية كاملة 360 درجة."
            ),
            esp32CodeSnippet = """
#define RADAR_PIN 13
#define BUZZER_PIN 21
void setup() {
  pinMode(RADAR_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);
}
void loop() {
  digitalWrite(BUZZER_PIN, digitalRead(RADAR_PIN));
}
            """.trimIndent()
        )
    }
}

data class EspDevice(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val token: String,
    val sensorType: SensorType = SensorType.MOTION_THERMAL
)
