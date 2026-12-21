package com.ahmad.esp32alarm.model

enum class SensorType(
    val id: String,
    val displayName: String,
    val description: String
) {
    MOTION_THERMAL(
        id = "MOTION_THERMAL",
        displayName = "حساس حرارة وحركة (PIR)",
        description = "يكشف عن الحركة عبر التغير في البصمة الحرارية للأجسام"
    ),
    MOTION_LIGHT(
        id = "MOTION_LIGHT",
        displayName = "حساس حركة مع ضوء",
        description = "يكشف حركة الإنسان ويقوم بتشغيل الإضاءة تلقائياً عند المرور"
    ),
    MOTION_GENERAL(
        id = "MOTION_GENERAL",
        displayName = "حساس حركة عام",
        description = "حساس رادار أو رصد حركة اعتيادي"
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
            sensorModel = "HC-SR501 / AM312 PIR Infrared Sensor (مطابق للصورة)",
            overview = "حساس الحركة الحراري بالأشعة تحت الحمراء لكشف البصمة الحرارية للأجسام الحية وتفعيل الزمور.",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c2/PIR_sensor.jpg/640px-PIR_sensor.jpg",
            pins = listOf(
                SensorPinWiring("VCC / V+", "ESP32 5V (طرف 5V أو VU)", 0xFFEF4444, "تغذية الحساس بالفولتية الموجبة 5V"),
                SensorPinWiring("OUT / SIG", "ESP32 G13 (دبوس 13)", 0xFF22C55E, "إشارة الاكتشاف الرقمية (HIGH عند الحركة)"),
                SensorPinWiring("GND", "ESP32 GND (الأرضي)", 0xFF1E293B, "الطرف الأرضي السالب المشترك"),
                SensorPinWiring("Buzzer (+)", "ESP32 G21 (دبوس 21)", 0xFF3B82F6, "الطرف الموجب للزمور الصوتي المرئي في الصورة")
            ),
            notes = listOf(
                "توصيل الحساس: VCC بـ 5V، GND بـ GND، و OUT بـ G13 (دبوس 13 المطبوع على البوردة).",
                "توصيل الزمور (Buzzer): الطرف الموجب بـ G21 (دبوس 21) والطرف السالب بـ GND.",
                "عند إضافة الجهاز في التطبيق، حدد «حساس حرارة وحركة (PIR)» ليتطابق مع الكود تماماً."
            ),
            esp32CodeSnippet = """
// ===== الكود الصحيح والمختبر لـ ESP32 (حساس PIR + الزمور على G21) =====
#define PIR_PIN 13       // موصول بدبوس G13 على بوردة ESP32
#define BUZZER_PIN 21    // موصول بدبوس G21 (صفارة الإنذار)

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);        // إعداد دبوس الحساس كدخل
  pinMode(BUZZER_PIN, OUTPUT);    // إعداد دبوس الزمور كمخرج
  digitalWrite(BUZZER_PIN, LOW);  // إيقاف الزمور في البداية
  Serial.println("System Initialized. Waiting for motion...");
}

void loop() {
  int motionState = digitalRead(PIR_PIN);
  
  if (motionState == HIGH) {
    Serial.println("🚨 تم رصد حركة! تشغيل الإنذار...");
    digitalWrite(BUZZER_PIN, HIGH); // تشغيل الزمور
  } else {
    digitalWrite(BUZZER_PIN, LOW);  // إيقاف الزمور
  }
  
  delay(100);
}
            """.trimIndent()
        )
        SensorType.MOTION_LIGHT -> SensorWiringInfo(
            sensorModel = "PIR + LDR Light Control Sensor Module",
            overview = "حساس الحركة الذكي مع خلية ضوئية (LDR) لتشغيل المصباح وتنبيه الهاتف في الظلام.",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a2/Light_dependent_resistor_LDR.jpg/640px-Light_dependent_resistor_LDR.jpg",
            pins = listOf(
                SensorPinWiring("VCC / V+", "ESP32 5V (طرف 5V أو VU)", 0xFFEF4444, "تغذية الحساس بالفولتية الموجبة 5V"),
                SensorPinWiring("OUT / SIG", "ESP32 G13 (دبوس 13)", 0xFFEAB308, "إشارة كشف الحركة إلى اللوحة"),
                SensorPinWiring("RELAY / LIGHT", "ESP32 G21 (دبوس 21)", 0xFF3B82F6, "أمر التحكم بمرحل الإضاءة"),
                SensorPinWiring("GND", "ESP32 GND (الأرضي)", 0xFF1E293B, "الطرف الأرضي السالب المشترك")
            ),
            notes = listOf(
                "الحساس يعمل تلقائياً أثناء الليل أو الإضاءة المنخفضة لتوفير الطاقة.",
                "حدد «حساس حركة مع ضوء» عند إضافة الجهاز في التطبيق ليتطابق مع الكود."
            ),
            esp32CodeSnippet = """
// ===== كود ESP32 لحساس الحركة والإضاءة =====
#define PIR_PIN 13       // موصول بدبوس G13
#define RELAY_LIGHT 21   // موصول بدبوس G21 (مرحل المصباح)

void setup() {
  Serial.begin(115200);
  pinMode(PIR_PIN, INPUT);
  pinMode(RELAY_LIGHT, OUTPUT);
  digitalWrite(RELAY_LIGHT, LOW);
}

void loop() {
  int motion = digitalRead(PIR_PIN);
  if (motion == HIGH) {
    digitalWrite(RELAY_LIGHT, HIGH);
  } else {
    digitalWrite(RELAY_LIGHT, LOW);
  }
  delay(100);
}
            """.trimIndent()
        )
        SensorType.MOTION_GENERAL -> SensorWiringInfo(
            sensorModel = "RCWL-0516 Microwave Radar Motion Sensor",
            overview = "حساس رادار ميكروويفي عالي الحساسية برؤية 360 درجة واختراق العوائق الخشبية والجدران.",
            imageUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/6/6f/Microwave_Motion_Sensor_Module_RCWL-0516.jpg/640px-Microwave_Motion_Sensor_Module_RCWL-0516.jpg",
            pins = listOf(
                SensorPinWiring("VIN / VCC", "ESP32 5V أو 3.3V", 0xFFEF4444, "تغذية الرادار"),
                SensorPinWiring("OUT", "ESP32 G13 (دبوس 13)", 0xFF22C55E, "خروج إشارة الحركة الرقمية"),
                SensorPinWiring("GND", "ESP32 GND (الأرضي)", 0xFF1E293B, "الطرف الأرضي السالب المشترك")
            ),
            notes = listOf(
                "يمتاز بالتغطية الشاملة 360 درجة بمدى تصل إلى 7-9 أمتار.",
                "حدد «حساس حركة عام» عند إضافة الجهاز في التطبيق."
            ),
            esp32CodeSnippet = """
// ===== كود ESP32 لحساس الرادار الميكروويفي =====
#define RADAR_PIN 13     // موصول بدبوس G13
#define ALARM_PIN 21     // موصول بدبوس G21

void setup() {
  Serial.begin(115200);
  pinMode(RADAR_PIN, INPUT);
  pinMode(ALARM_PIN, OUTPUT);
}

void loop() {
  int radarMotion = digitalRead(RADAR_PIN);
  if (radarMotion == HIGH) {
    digitalWrite(ALARM_PIN, HIGH);
  } else {
    digitalWrite(ALARM_PIN, LOW);
  }
  delay(100);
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
