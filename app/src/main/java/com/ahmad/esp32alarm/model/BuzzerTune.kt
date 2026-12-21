package com.ahmad.esp32alarm.model

enum class BuzzerTune(
    val id: String,
    val label: String,
    val description: String
) {
    BIRTHDAY("BIRTHDAY", "عيد الميلاد", "لحن احتفالي"),
    ARCADE("ARCADE", "أركيد", "لحن ألعاب أصلي"),
    ALARM("ALARM", "إنذار", "تنبيه متناوب"),
    CONTINUOUS("CONTINUOUS", "مستمر", "نغمة ثابتة"),
    POLICE("POLICE", "شرطة", "صفارة متناوبة"),
    DOUBLE_PULSE("DOUBLE_PULSE", "نبض مزدوج", "تنبيه سريع");

    companion object {
        fun fromId(id: String?): BuzzerTune =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ALARM
    }
}
