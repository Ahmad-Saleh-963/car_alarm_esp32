package com.ahmad.esp32alarm.model

data class EspDevice(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val token: String
)
