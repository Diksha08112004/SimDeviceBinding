//package com.example.devicesimbindingdemo
//
//import android.Manifest
//import android.app.Activity
//import android.content.BroadcastReceiver
//import android.content.Context
//import android.content.Intent
//import android.content.IntentFilter
//import android.content.pm.PackageManager
//import android.util.Log
//import androidx.activity.result.ActivityResultLauncher
//import androidx.activity.result.contract.ActivityResultContracts
//import androidx.core.app.ActivityCompat
//import com.google.android.gms.auth.api.phone.SmsRetriever
//import com.google.android.gms.auth.api.phone.SmsRetrieverClient
//import com.google.android.gms.common.api.CommonStatusCodes
//import com.google.android.gms.common.api.Status
//
//class SmsConsentHelper(
//    private val activity: Activity,
//    private val onOtpReceived: (String) -> Unit,
//    private val onError: (String) -> Unit
//) {
//
//    private var smsReceiver: BroadcastReceiver? = null
//    private lateinit var consentLauncher: ActivityResultLauncher<Intent>
//    private val TAG = "SmsConsentHelper"
//
//    init {
//        Log.d(TAG, "🔧 Initializing SMS Consent Helper")
//        registerConsentLauncher()
//    }
//
//    private fun registerConsentLauncher() {
//        consentLauncher = activity.registerForActivityResult(
//            ActivityResultContracts.StartActivityForResult()
//        ) { result ->
//            Log.d(TAG, "📥 Consent launcher result: ${result.resultCode}")
//            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
//                val message = result.data?.getStringExtra(SmsRetriever.EXTRA_SMS_MESSAGE)
//                Log.d(TAG, "   SMS Message received: $message")
//                val otp = extractOtp(message)
//                if (!otp.isNullOrEmpty()) {
//                    Log.d(TAG, "✅ OTP extracted: $otp")
//                    onOtpReceived(otp)
//                } else {
//                    Log.e(TAG, "❌ Failed to extract OTP from message")
//                    onError("Failed to extract OTP from SMS")
//                }
//            } else {
//                Log.e(TAG, "❌ User denied consent or error occurred")
//                onError("User denied permission to read SMS")
//            }
//        }
//    }
//
//    fun startListening() {
//        Log.d(TAG, "📡 Starting SMS User Consent API listener")
//
//        // Check for phone permission (needed for SMS retriever)
//        if (ActivityCompat.checkSelfPermission(
//                activity,
//                Manifest.permission.READ_PHONE_STATE
//            ) != PackageManager.PERMISSION_GRANTED
//        ) {
//            Log.e(TAG, "❌ READ_PHONE_STATE permission not granted")
//            onError("Phone permission required for SMS auto-read")
//            return
//        }
//
//        val client: SmsRetrieverClient = SmsRetriever.getClient(activity)
//        val task = client.startSmsUserConsent(null)  // null = listen for SMS from any sender
//
//        task.addOnSuccessListener {
//            Log.d(TAG, "✅ SMS User Consent API started successfully")
//            Log.d(TAG, "   Listening for OTP messages (5 minute timeout)")
//            registerBroadcastReceiver()
//        }
//
//        task.addOnFailureListener { e ->
//            Log.e(TAG, "❌ Failed to start SMS User Consent API: ${e.message}")
//            onError("Failed to start OTP listener: ${e.message}")
//        }
//    }
//
//    private fun registerBroadcastReceiver() {
//        Log.d(TAG, "📡 Registering broadcast receiver for SMS")
//
//        smsReceiver = object : BroadcastReceiver() {
//            override fun onReceive(context: Context, intent: Intent) {
//                if (SmsRetriever.SMS_RETRIEVED_ACTION == intent.action) {
//                    Log.d(TAG, "📨 SMS message intercepted")
//                    val extras = intent.extras
//                    val status = extras?.get(SmsRetriever.EXTRA_STATUS) as Status
//
//                    when (status.statusCode) {
//                        CommonStatusCodes.SUCCESS -> {
//                            Log.d(TAG, "✅ SMS retrieval successful")
//                            val consentIntent = extras.getParcelable<Intent>(SmsRetriever.EXTRA_CONSENT_INTENT)
//                            if (consentIntent != null) {
//                                Log.d(TAG, "   Launching consent dialog for user")
//                                consentLauncher.launch(consentIntent)
//                            } else {
//                                Log.e(TAG, "❌ Consent intent is null")
//                                onError("Failed to get consent intent")
//                            }
//                        }
//                        CommonStatusCodes.TIMEOUT -> {
//                            Log.w(TAG, "⏰ SMS retrieval timed out (5 minutes)")
//                            onError("SMS retrieval timed out. Please enter OTP manually.")
//                            stopListening()
//                        }
//                        else -> {
//                            Log.e(TAG, "❌ Unknown status: ${status.statusCode}")
//                            onError("Unexpected error: ${status.statusCode}")
//                        }
//                    }
//                }
//            }
//        }
//
//        // Register receiver with proper flags for different Android versions
//        val intentFilter = IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION)
//        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
//            activity.registerReceiver(smsReceiver, intentFilter, android.content.Context.RECEIVER_EXPORTED)
//            Log.d(TAG, "   Registered with RECEIVER_EXPORTED for Android 13+")
//        } else {
//            activity.registerReceiver(smsReceiver, intentFilter)
//            Log.d(TAG, "   Registered for Android 12-")
//        }
//    }
//
//    private fun extractOtp(message: String?): String? {
//        if (message.isNullOrEmpty()) {
//            Log.d(TAG, "   Message is null or empty")
//            return null
//        }
//
//        Log.d(TAG, "   Extracting OTP from: $message")
//
//        // Pattern for 4-6 digit OTP
//        val otpPattern = Regex("\\b\\d{4,6}\\b")
//        val otp = otpPattern.find(message)?.value
//
//        Log.d(TAG, "   Extracted OTP: ${otp ?: "null"}")
//        return otp
//    }
//
//    fun stopListening() {
//        Log.d(TAG, "🛑 Stopping SMS listener")
//        smsReceiver?.let {
//            try {
//                activity.unregisterReceiver(it)
//                Log.d(TAG, "   Broadcast receiver unregistered")
//            } catch (e: IllegalArgumentException) {
//                Log.w(TAG, "   Receiver already unregistered: ${e.message}")
//            }
//        }
//        smsReceiver = null
//    }
//}