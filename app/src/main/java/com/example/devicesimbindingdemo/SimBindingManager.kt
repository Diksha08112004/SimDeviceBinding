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
        private const val TAG = "SimBinding"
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
            Log.e(TAG, "SecurityException getting Operator Name: ${e.message}")
            null
        }
    }

    fun getSimOperatorCode(): String? {
        if (!hasPhonePermission()) return null
        return try {
            telephonyManager.simOperator
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException getting Operator Code: ${e.message}")
            null
        }
    }

    fun getSimCountryIso(): String? {
        if (!hasPhonePermission()) return null
        return try {
            telephonyManager.simCountryIso
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException getting Country ISO: ${e.message}")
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

    fun generateSimHash(): String {
        Log.d(TAG, "🔐 Generating SIM hash...")
        val operatorName = getSimOperatorName() ?: "unknown"
        val operatorCode = getSimOperatorCode() ?: "unknown"
        val countryIso = getSimCountryIso() ?: "unknown"
        val simData = "$operatorName|$operatorCode|$countryIso"

        Log.d(TAG, "   Operator Name: $operatorName")
        Log.d(TAG, "   Operator Code: $operatorCode")
        Log.d(TAG, "   Country ISO: $countryIso")
        Log.d(TAG, "   Raw SIM Data: $simData")

        val hash = hashSHA256(simData)
        Log.d(TAG, "   Generated Hash: $hash")

        return hash
    }

    fun saveSimBinding(simHash: String, msisdn: String?) {
        Log.d(TAG, "💾 Saving SIM binding to SharedPreferences")
        Log.d(TAG, "   SIM Hash: ${simHash.take(32)}...")
        Log.d(TAG, "   MSISDN: ${msisdn ?: "null"}")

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

        Log.d(TAG, "✅ SIM binding saved successfully")
        Log.d(TAG, "   Bound Operator: ${getSimOperatorName()}")
        Log.d(TAG, "   Bound at: ${java.util.Date(System.currentTimeMillis())}")
    }

    fun verifyCurrentSim(): SimVerificationResult {
        Log.d(TAG, "🔍 Verifying current SIM...")

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)
        val savedOperator = prefs.getString(KEY_BOUND_OPERATOR, null)

        if (!isBound || savedOperator == null) {
            Log.d(TAG, "⚠️ SIM not bound yet")
            return SimVerificationResult.NotBound
        }

        if (!hasPhonePermission()) {
            Log.e(TAG, "❌ Permission denied - cannot verify SIM")
            return SimVerificationResult.PermissionDenied
        }

        val currentOperator = getSimOperatorName()
        Log.d(TAG, "   Saved Operator: $savedOperator")
        Log.d(TAG, "   Current Operator: $currentOperator")

        return if (currentOperator != null && currentOperator == savedOperator) {
            Log.d(TAG, "✅ SIM verified - operator matches")
            SimVerificationResult.Verified
        } else {
            Log.w(TAG, "❌ SIM mismatch - different operator detected")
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
        Log.d(TAG, "🗑️ Clearing SIM binding")
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        Log.d(TAG, "✅ SIM binding cleared")
    }

    fun logSimDetails() {
        Log.d("SIM_DETAILS", "╔══════════════════════════════════════════════════════════════╗")
        Log.d("SIM_DETAILS", "║                    📱 SIM CARD DETAILS                        ║")
        Log.d("SIM_DETAILS", "╠══════════════════════════════════════════════════════════════╣")

        if (!hasPhonePermission()) {
            Log.d("SIM_DETAILS", "║ ⚠️ PHONE PERMISSION NOT GRANTED                              ║")
            Log.d("SIM_DETAILS", "╚══════════════════════════════════════════════════════════════╝")
            return
        }

        Log.d("SIM_DETAILS", "║ SIM State          : ${getSimStateString()}")
        Log.d("SIM_DETAILS", "║ Operator Name      : ${getSimOperatorName() ?: "null"}")
        Log.d("SIM_DETAILS", "║ Operator Code      : ${getSimOperatorCode() ?: "null"}")
        Log.d("SIM_DETAILS", "║ Country ISO        : ${getSimCountryIso() ?: "null"}")
        Log.d("SIM_DETAILS", "║──────────────────────────────────────────────────────────────║")
        Log.d("SIM_DETAILS", "║ SIM Hash (Current) : ${generateSimHash()}")

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedOperator = prefs.getString(KEY_BOUND_OPERATOR, null)
        val savedHash = prefs.getString(KEY_SIM_HASH, null)
        val isBound = prefs.getBoolean(KEY_IS_BOUND, false)

        if (isBound && savedOperator != null) {
            Log.d("SIM_DETAILS", "╠══════════════════════════════════════════════════════════════╣")
            Log.d("SIM_DETAILS", "║ 📦 SAVED SIM BINDING                                          ║")
            Log.d("SIM_DETAILS", "║ Saved Operator     : $savedOperator")
            Log.d("SIM_DETAILS", "║ Saved Operator Code: ${prefs.getString(KEY_BOUND_OPERATOR_CODE, "null")}")
            Log.d("SIM_DETAILS", "║ Saved Hash         : ${savedHash?.take(32)}...")
            Log.d("SIM_DETAILS", "║ Bound At           : ${java.util.Date(prefs.getLong(KEY_BOUND_TIMESTAMP, 0))}")
            val currentOperator = getSimOperatorName()
            Log.d("SIM_DETAILS", "║ Current vs Saved   : ${if (currentOperator == savedOperator) "✅ MATCH" else "❌ MISMATCH"}")
        } else {
            Log.d("SIM_DETAILS", "║──────────────────────────────────────────────────────────────║")
            Log.d("SIM_DETAILS", "║ 📦 No saved SIM binding found                                 ║")
        }

        Log.d("SIM_DETAILS", "╚══════════════════════════════════════════════════════════════╝")
    }

    fun logSimVerification() {
        val result = verifyCurrentSim()
        Log.d("SIM_VERIFY", "🔍 SIM Verification Result: $result")
        when (result) {
            SimVerificationResult.Verified -> Log.d("SIM_VERIFY", "✅ SIM is VERIFIED - matches saved binding")
            SimVerificationResult.NotBound -> Log.d("SIM_VERIFY", "⚠️ SIM is NOT BOUND - no saved binding found")
            SimVerificationResult.Mismatch -> Log.d("SIM_VERIFY", "❌ SIM MISMATCH - different SIM detected")
            SimVerificationResult.PermissionDenied -> Log.d("SIM_VERIFY", "🚫 Permission denied - cannot verify SIM")
        }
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