package com.ahmad.esp32alarm.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import com.ahmad.esp32alarm.model.EspDevice
import com.ahmad.esp32alarm.model.SensorType
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecurePreferences(context: Context) {

    companion object {
        private const val TAG = "SecurePreferences"
    }

    private val prefs = context.getSharedPreferences(
        "secure_alarm",
        Context.MODE_PRIVATE
    )

    private val alias = "ESP32_ALARM_KEY"

    private fun getKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)

        val existing = keyStore.getKey(alias, null)
        if (existing is SecretKey) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )

        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(
                    KeyProperties.ENCRYPTION_PADDING_NONE
                )
                .setRandomizedEncryptionRequired(true)
                .build()
        )

        return generator.generateKey()
    }

    fun save(host: String, token: String) {
        try {
            val json = JSONObject().apply {
                put("host", host)
                put("token", token)
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getKey())
            val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
            val payload = JSONObject().apply {
                put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }
            prefs.edit { putString("active_config", payload.toString()) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save the active device credentials", e)
            throw IllegalStateException("Could not save active ESP32 credentials", e)
        }
    }

    fun load(): Pair<String, String>? {
        return loadActiveConfig()
            ?: loadDevices().firstOrNull()?.let { Pair(it.host, it.token) }
    }

    fun clearActive() {
        prefs.edit { remove("active_config") }
    }

    fun saveDevices(devices: List<EspDevice>) {
        try {
            val jsonArray = JSONArray()
            for (dev in devices) {
                val obj = JSONObject().apply {
                    put("id", dev.id)
                    put("name", dev.name)
                    put("host", dev.host)
                    put("token", dev.token)
                    put("sensorType", dev.sensorType.id)
                }
                jsonArray.put(obj)
            }

            val jsonStr = JSONObject().apply {
                put("devices", jsonArray)
            }.toString()

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getKey())

            val encrypted = cipher.doFinal(jsonStr.toByteArray(Charsets.UTF_8))

            val payload = JSONObject().apply {
                put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            }

            prefs.edit { putString("config_v2", payload.toString()) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save the ESP32 device list", e)
            throw IllegalStateException("Could not save ESP32 devices", e)
        }
    }

    fun loadDevices(): List<EspDevice> {
        return try {
            val payloadStr = prefs.getString("config_v2", null)
            if (payloadStr == null) {
                // Fallback to legacy v1 load
                val legacy = loadLegacy()
                return if (legacy != null) {
                    listOf(EspDevice(name = "جهاز رئيسي", host = legacy.first, token = legacy.second, sensorType = SensorType.MOTION_THERMAL))
                } else {
                    emptyList()
                }
            }

            val payload = JSONObject(payloadStr)
            val iv = Base64.decode(payload.getString("iv"), Base64.NO_WRAP)
            val data = Base64.decode(payload.getString("data"), Base64.NO_WRAP)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(128, iv))

            val json = JSONObject(String(cipher.doFinal(data), Charsets.UTF_8))
            val jsonArray = json.getJSONArray("devices")
            val list = mutableListOf<EspDevice>()

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    EspDevice(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        name = obj.getString("name"),
                        host = obj.getString("host"),
                        token = obj.getString("token"),
                        sensorType = SensorType.fromId(obj.optString("sensorType", SensorType.MOTION_THERMAL.id))
                    )
                )
            }
            list
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load the ESP32 device list", e)
            emptyList()
        }
    }

    private fun loadLegacy(): Pair<String, String>? {
        return loadEncryptedPair("config")
    }

    private fun loadActiveConfig(): Pair<String, String>? {
        return loadEncryptedPair("active_config")
    }

    private fun loadEncryptedPair(key: String): Pair<String, String>? {
        return try {
            val payload = JSONObject(prefs.getString(key, null) ?: return null)
            val iv = Base64.decode(payload.getString("iv"), Base64.NO_WRAP)
            val data = Base64.decode(payload.getString("data"), Base64.NO_WRAP)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(128, iv))

            val json = JSONObject(String(cipher.doFinal(data), Charsets.UTF_8))
            Pair(json.getString("host"), json.getString("token"))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt saved credentials in $key", e)
            null
        }
    }

}
