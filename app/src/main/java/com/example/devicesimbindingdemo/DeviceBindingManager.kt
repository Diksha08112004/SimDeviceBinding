package com.example.devicesimbindingdemo

import android.content.Context
import android.provider.Settings
import android.os.Build
import android.util.Log
import java.security.MessageDigest

class DeviceBindingManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "DeviceBindingPrefs"
        private const val KEY_DEVICE_FINGERPRINT = "device_fingerprint"
        private const val KEY_IS_BOUND = "is_device_bound"
        private const val KEY_BOUND_TIMESTAMP = "bound_timestamp"
    }

    fun generateDeviceFingerprint(): String {
        val fingerprint = StringBuilder()

        fingerprint.append("BRAND=${Build.BRAND}|")
        fingerprint.append("MODEL=${Build.MODEL}|")
        fingerprint.append("DEVICE=${Build.DEVICE}|")
        fingerprint.append("PRODUCT=${Build.PRODUCT}|")
        fingerprint.append("MANUFACTURER=${Build.MANUFACTURER}|")
        fingerprint.append("HARDWARE=${Build.HARDWARE}|")
        fingerprint.append("BOARD=${Build.BOARD}|")

        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        )
        fingerprint.append("ANDROID_ID=$androidId|")

        fingerprint.append("SDK=${Build.VERSION.SDK_INT}|")
        fingerprint.append("RELEASE=${Build.VERSION.RELEASE}|")

        return hashSHA256(fingerprint.toString())
    }

    fun saveDeviceBinding(deviceFingerprint: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString(KEY_DEVICE_FINGERPRINT, deviceFingerprint)
            putBoolean(KEY_IS_BOUND, true)
            putLong(KEY_BOUND_TIMESTAMP, System.currentTimeMillis())
            apply()
        }
    }

    fun verifyCurrentDevice(): VerificationResult {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedFingerprint = prefs.getString(KEY_DEVICE_FINGERPRINT, null)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)

        if (!isBound || savedFingerprint == null) {
            return VerificationResult.NotBound
        }

        val currentFingerprint = generateDeviceFingerprint()
        return if (savedFingerprint == currentFingerprint) {
            VerificationResult.Verified
        } else {
            VerificationResult.Mismatch
        }
    }

    fun getBindingInfo(): BindingInfo {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fingerprint = prefs.getString(KEY_DEVICE_FINGERPRINT, null)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)
        val timestamp = prefs.getLong(KEY_BOUND_TIMESTAMP, 0)

        return BindingInfo(
            isBound = isBound,
            deviceFingerprint = fingerprint,
            boundTimestamp = timestamp
        )
    }

    fun clearBinding() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }

    private fun hashSHA256(input: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }

    fun logAllDeviceInfo() {
        Log.d("DeviceBinding", "========== DEVICE INFORMATION ==========")
        Log.d("DeviceBinding", "Brand: ${Build.BRAND}")
        Log.d("DeviceBinding", "Model: ${Build.MODEL}")
        Log.d("DeviceBinding", "Android ID: ${Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)}")
        Log.d("DeviceBinding", "Generated Fingerprint: ${generateDeviceFingerprint()}")
        Log.d("DeviceBinding", "==========================================")
    }

    sealed class VerificationResult {
        object Verified : VerificationResult()
        object NotBound : VerificationResult()
        object Mismatch : VerificationResult()
    }

    data class BindingInfo(
        val isBound: Boolean,
        val deviceFingerprint: String?,
        val boundTimestamp: Long
    )
}