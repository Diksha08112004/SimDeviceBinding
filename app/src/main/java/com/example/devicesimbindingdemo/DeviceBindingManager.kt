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
        private const val TAG = "DeviceBinding"
    }

    fun generateDeviceFingerprint(): String {
        Log.d(TAG, "🔐 Generating device fingerprint...")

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

        val fingerprintString = fingerprint.toString()
        Log.d(TAG, "   Raw fingerprint data: $fingerprintString")

        val hash = hashSHA256(fingerprintString)
        Log.d(TAG, "   Generated Hash: $hash")

        return hash
    }

    fun saveDeviceBinding(deviceFingerprint: String) {
        Log.d(TAG, "💾 Saving device binding to SharedPreferences")
        Log.d(TAG, "   Fingerprint: ${deviceFingerprint.take(32)}...")

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString(KEY_DEVICE_FINGERPRINT, deviceFingerprint)
            putBoolean(KEY_IS_BOUND, true)
            putLong(KEY_BOUND_TIMESTAMP, System.currentTimeMillis())
            apply()
        }

        Log.d(TAG, "✅ Device binding saved successfully")
        Log.d(TAG, "   Bound at: ${java.util.Date(System.currentTimeMillis())}")
    }

    fun verifyCurrentDevice(): VerificationResult {
        Log.d(TAG, "🔍 Verifying current device...")

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedFingerprint = prefs.getString(KEY_DEVICE_FINGERPRINT, null)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)

        if (!isBound || savedFingerprint == null) {
            Log.d(TAG, "⚠️ Device not bound yet")
            return VerificationResult.NotBound
        }

        val currentFingerprint = generateDeviceFingerprint()
        Log.d(TAG, "   Saved fingerprint: ${savedFingerprint.take(32)}...")
        Log.d(TAG, "   Current fingerprint: ${currentFingerprint.take(32)}...")

        return if (savedFingerprint == currentFingerprint) {
            Log.d(TAG, "✅ Device verified - fingerprints match")
            VerificationResult.Verified
        } else {
            Log.w(TAG, "❌ Device mismatch - different device detected")
            VerificationResult.Mismatch
        }
    }

    fun getBindingInfo(): BindingInfo {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fingerprint = prefs.getString(KEY_DEVICE_FINGERPRINT, null)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)
        val timestamp = prefs.getLong(KEY_BOUND_TIMESTAMP, 0)

        Log.d(TAG, "📋 Retrieving binding info")
        Log.d(TAG, "   Is Bound: $isBound")
        Log.d(TAG, "   Timestamp: ${if (timestamp > 0) java.util.Date(timestamp) else "Never"}")

        return BindingInfo(
            isBound = isBound,
            deviceFingerprint = fingerprint,
            boundTimestamp = timestamp
        )
    }

    fun clearBinding() {
        Log.d(TAG, "🗑️ Clearing device binding")
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        Log.d(TAG, "✅ Device binding cleared")
    }

    private fun hashSHA256(input: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Error generating hash: ${e.message}")
            ""
        }
    }

    fun logDeviceDetails() {
        Log.d("DEVICE_DETAILS", "╔══════════════════════════════════════════════════════════════╗")
        Log.d("DEVICE_DETAILS", "║                    📱 DEVICE DETAILS                         ║")
        Log.d("DEVICE_DETAILS", "╠══════════════════════════════════════════════════════════════╣")
        Log.d("DEVICE_DETAILS", "║ Brand          : ${Build.BRAND}")
        Log.d("DEVICE_DETAILS", "║ Model          : ${Build.MODEL}")
        Log.d("DEVICE_DETAILS", "║ Manufacturer   : ${Build.MANUFACTURER}")
        Log.d("DEVICE_DETAILS", "║ Hardware       : ${Build.HARDWARE}")
        Log.d("DEVICE_DETAILS", "║ Device         : ${Build.DEVICE}")
        Log.d("DEVICE_DETAILS", "║ Product        : ${Build.PRODUCT}")
        Log.d("DEVICE_DETAILS", "║ Board          : ${Build.BOARD}")
        Log.d("DEVICE_DETAILS", "║ Android ID     : ${Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)}")
        Log.d("DEVICE_DETAILS", "║ SDK Version    : ${Build.VERSION.SDK_INT}")
        Log.d("DEVICE_DETAILS", "║ OS Release     : ${Build.VERSION.RELEASE}")
        Log.d("DEVICE_DETAILS", "║ Security Patch : ${Build.VERSION.SECURITY_PATCH ?: "N/A"}")
        Log.d("DEVICE_DETAILS", "║──────────────────────────────────────────────────────────────║")
        Log.d("DEVICE_DETAILS", "║ Device Fingerprint (Current):")
        Log.d("DEVICE_DETAILS", "║ ${generateDeviceFingerprint()}")

        val bindingInfo = getBindingInfo()
        if (bindingInfo.isBound) {
            Log.d("DEVICE_DETAILS", "╠══════════════════════════════════════════════════════════════╣")
            Log.d("DEVICE_DETAILS", "║ 📦 SAVED DEVICE BINDING                                       ║")
            Log.d("DEVICE_DETAILS", "║ Saved Fingerprint : ${bindingInfo.deviceFingerprint?.take(32)}...")
            Log.d("DEVICE_DETAILS", "║ Bound At          : ${java.util.Date(bindingInfo.boundTimestamp)}")
            val verifyResult = verifyCurrentDevice()
            Log.d("DEVICE_DETAILS", "║ Verification      : ${if (verifyResult is VerificationResult.Verified) "✅ MATCH" else "❌ MISMATCH"}")
        }

        Log.d("DEVICE_DETAILS", "╚══════════════════════════════════════════════════════════════╝")
    }

    fun logDeviceVerification() {
        val result = verifyCurrentDevice()
        Log.d("DEVICE_VERIFY", "🔍 Device Verification Result: $result")
        when (result) {
            VerificationResult.Verified -> Log.d("DEVICE_VERIFY", "✅ Device is VERIFIED - matches saved fingerprint")
            VerificationResult.NotBound -> Log.d("DEVICE_VERIFY", "⚠️ Device is NOT BOUND - no saved fingerprint found")
            VerificationResult.Mismatch -> Log.d("DEVICE_VERIFY", "❌ DEVICE MISMATCH - different device detected")
        }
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