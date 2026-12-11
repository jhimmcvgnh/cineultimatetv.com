package com.nuvio.tv.core.auth

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest
import java.util.UUID

object CineAuthStorage {
    private const val PREFS_NAME = "cine_ultimate_auth"
    private const val PAYMENT_PREFS_NAME = "cine_ultimate_payment_state"
    private const val KEY_DEVICE_FINGERPRINT = "cine_hw_device_fingerprint_v1"

    @Volatile
    private var preferences: SharedPreferences? = null

    @Volatile
    private var paymentPreferences: SharedPreferences? = null

    @Volatile
    private var cachedDeviceFingerprint: String? = null

    @SuppressLint("HardwareIds")
    fun initialize(context: Context) {
        val appContext = context.applicationContext ?: context
        preferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val payPrefs = appContext.getSharedPreferences(PAYMENT_PREFS_NAME, Context.MODE_PRIVATE)
        paymentPreferences = payPrefs

        val existing = payPrefs.getString(KEY_DEVICE_FINGERPRINT, null)?.trim()?.takeIf { it.isNotBlank() }
        if (existing != null) {
            cachedDeviceFingerprint = existing
            return
        }

        val androidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()?.trim()?.lowercase().orEmpty()

        val hwRaw = buildString {
            if (androidId.isNotBlank() && androidId != "9774d56d682e549c") {
                append("aid:").append(androidId)
            } else {
                append("fb:").append(UUID.randomUUID().toString())
            }
            append("|b:").append(Build.BOARD.orEmpty())
            append("|br:").append(Build.BRAND.orEmpty())
            append("|d:").append(Build.DEVICE.orEmpty())
            append("|hw:").append(Build.HARDWARE.orEmpty())
            append("|m:").append(Build.MODEL.orEmpty())
        }
        val computed = "and_${sha256Hex(hwRaw)}"
        cachedDeviceFingerprint = computed
        payPrefs.edit().putString(KEY_DEVICE_FINGERPRINT, computed).apply()
    }

    fun loadValue(key: String): String? =
        preferences?.getString(key, null)

    fun saveValue(key: String, value: String?) {
        val editor = preferences?.edit() ?: return
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }

    fun loadPaymentValue(key: String): String? =
        paymentPreferences?.getString(key, null)

    fun savePaymentValue(key: String, value: String?) {
        val editor = paymentPreferences?.edit() ?: return
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }

    fun loadDeviceFingerprint(): String {
        cachedDeviceFingerprint?.takeIf { it.isNotBlank() }?.let { return it }
        paymentPreferences?.getString(KEY_DEVICE_FINGERPRINT, null)?.takeIf { it.isNotBlank() }?.let {
            cachedDeviceFingerprint = it
            return it
        }
        val fallbackRaw = "${Build.BOARD}|${Build.BRAND}|${Build.DEVICE}|${Build.HARDWARE}|${Build.MODEL}"
        val computed = "and_${sha256Hex(fallbackRaw)}"
        cachedDeviceFingerprint = computed
        paymentPreferences?.edit()?.putString(KEY_DEVICE_FINGERPRINT, computed)?.apply()
        return computed
    }

    fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
