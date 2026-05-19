package com.example.devicesimbindingdemo

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import android.util.Log

class BiometricAuthManager(private val context: Context) {

    fun isBiometricAvailable(): Boolean {
        val biometricManager = BiometricManager.from(context)
        val result = biometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
        val isAvailable = result == BiometricManager.BIOMETRIC_SUCCESS
        Log.d("BIOMETRIC", "Biometric available: $isAvailable (result code: $result)")
        return isAvailable
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "Biometric Authentication",
        onSuccess: () -> Unit,
        onFailure: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        Log.d("BIOMETRIC", "🔐 Starting biometric authentication")
        Log.d("BIOMETRIC", "   Title: $title")

        val executor = ContextCompat.getMainExecutor(context)

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Verify your identity")
            .setNegativeButtonText("Cancel")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()

        val biometricPrompt = BiometricPrompt(activity, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    Log.d("BIOMETRIC", "✅ Biometric authentication succeeded")
                    onSuccess()
                }
                override fun onAuthenticationFailed() {
                    Log.w("BIOMETRIC", "❌ Biometric authentication failed")
                    onFailure()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    Log.e("BIOMETRIC", "❌ Biometric error: $errString (code: $errorCode)")
                    onError(errString.toString())
                }
            })

        biometricPrompt.authenticate(promptInfo)
        Log.d("BIOMETRIC", "   Biometric prompt displayed")
    }
}