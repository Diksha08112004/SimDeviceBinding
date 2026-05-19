package com.example.devicesimbindingdemo

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.ActivityCompat
import java.security.MessageDigest

class SimBindingManager(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "SimBindingPrefs"
        private const val KEY_SIM_HASH = "sim_hash"
        private const val KEY_MSISDN = "msisdn"
        private const val KEY_IS_BOUND = "is_sim_bound"
        private const val KEY_BOUND_TIMESTAMP = "sim_bound_timestamp"
        private const val KEY_BOUND_OPERATOR = "bound_operator"
        private const val KEY_BOUND_OPERATOR_CODE = "bound_operator_code"
    }

    private val telephonyManager: TelephonyManager by lazy {
        context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    }

    fun hasPhonePermission(): Boolean {
        return ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getSimOperatorName(): String? {
        if (!hasPhonePermission()) return null
        return try {
            telephonyManager.simOperatorName
        } catch (e: SecurityException) {
            Log.e("SIMBinding", "SecurityException getting Operator Name: ${e.message}")
            null
        }
    }

    fun getSimOperatorCode(): String? {
        if (!hasPhonePermission()) return null
        return try {
            telephonyManager.simOperator
        } catch (e: SecurityException) {
            Log.e("SIMBinding", "SecurityException getting Operator Code: ${e.message}")
            null
        }
    }

    fun getSimCountryIso(): String? {
        if (!hasPhonePermission()) return null
        return try {
            telephonyManager.simCountryIso
        } catch (e: SecurityException) {
            Log.e("SIMBinding", "SecurityException getting Country ISO: ${e.message}")
            null
        }
    }

    fun getSimStateString(): String {
        return when (telephonyManager.simState) {
            TelephonyManager.SIM_STATE_ABSENT -> "ABSENT (No SIM Card)"
            TelephonyManager.SIM_STATE_UNKNOWN -> "UNKNOWN"
            TelephonyManager.SIM_STATE_PIN_REQUIRED -> "PIN REQUIRED"
            TelephonyManager.SIM_STATE_PUK_REQUIRED -> "PUK REQUIRED"
            TelephonyManager.SIM_STATE_NETWORK_LOCKED -> "NETWORK LOCKED"
            TelephonyManager.SIM_STATE_READY -> "READY (SIM Card Present)"
            else -> "UNKNOWN STATE: ${telephonyManager.simState}"
        }
    }

    /**
     * Generate SIM hash using only accessible data (Android 10+ compatible)
     */
    fun generateSimHash(): String {
        val operatorName = getSimOperatorName() ?: "unknown"
        val operatorCode = getSimOperatorCode() ?: "unknown"
        val countryIso = getSimCountryIso() ?: "unknown"
        val simData = "$operatorName|$operatorCode|$countryIso"
        return hashSHA256(simData)
    }

    fun saveSimBinding(simHash: String, msisdn: String?) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().apply {
            putString(KEY_SIM_HASH, simHash)
            putString(KEY_MSISDN, msisdn)
            putString(KEY_BOUND_OPERATOR, getSimOperatorName())
            putString(KEY_BOUND_OPERATOR_CODE, getSimOperatorCode())
            putBoolean(KEY_IS_BOUND, true)
            putLong(KEY_BOUND_TIMESTAMP, System.currentTimeMillis())
            apply()
        }
        Log.d("SIMBinding", "SIM binding saved with operator: ${getSimOperatorName()}")
    }

    fun verifyCurrentSim(): SimVerificationResult {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)
        val savedOperator = prefs.getString(KEY_BOUND_OPERATOR, null)

        if (!isBound || savedOperator == null) {
            return SimVerificationResult.NotBound
        }

        if (!hasPhonePermission()) {
            return SimVerificationResult.PermissionDenied
        }

        val currentOperator = getSimOperatorName()
        return if (currentOperator != null && currentOperator == savedOperator) {
            SimVerificationResult.Verified
        } else {
            SimVerificationResult.Mismatch
        }
    }

    fun getSavedOperator(): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_BOUND_OPERATOR, null)
    }

    fun getBindingInfo(): SimBindingInfo {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SimBindingInfo(
            isBound = prefs.getBoolean(KEY_IS_BOUND, false),
            simHash = prefs.getString(KEY_SIM_HASH, null),
            msisdn = prefs.getString(KEY_MSISDN, null),
            boundTimestamp = prefs.getLong(KEY_BOUND_TIMESTAMP, 0)
        )
    }

    fun clearBinding() {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        Log.d("SIMBinding", "SIM binding cleared")
    }

    fun logAllSimInfo() {
        Log.d("SIMBinding", "========== SIM INFORMATION ==========")
        if (!hasPhonePermission()) {
            Log.d("SIMBinding", "⚠️ PHONE PERMISSION NOT GRANTED")
            return
        }
        Log.d("SIMBinding", "SIM State: ${getSimStateString()}")
        Log.d("SIMBinding", "Operator Name: ${getSimOperatorName()}")
        Log.d("SIMBinding", "Operator Code: ${getSimOperatorCode()}")
        Log.d("SIMBinding", "Country ISO: ${getSimCountryIso()}")
        Log.d("SIMBinding", "Generated SIM Hash: ${generateSimHash()}")
        Log.d("SIMBinding", "=====================================")
    }

    private fun hashSHA256(input: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            bytes.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            Log.e("SIMBinding", "Error generating hash: ${e.message}")
            ""
        }
    }

    sealed class SimVerificationResult {
        object Verified : SimVerificationResult()
        object NotBound : SimVerificationResult()
        object Mismatch : SimVerificationResult()
        object PermissionDenied : SimVerificationResult()
    }

    data class SimBindingInfo(
        val isBound: Boolean,
        val simHash: String?,
        val msisdn: String?,
        val boundTimestamp: Long
    )
}