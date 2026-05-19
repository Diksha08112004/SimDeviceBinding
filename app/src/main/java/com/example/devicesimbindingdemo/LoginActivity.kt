package com.example.devicesimbindingdemo

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Context.RECEIVER_EXPORTED
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telephony.TelephonyManager
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.phone.SmsRetriever
import com.google.android.gms.auth.api.phone.SmsRetrieverClient
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import kotlinx.coroutines.*

class LoginActivity : AppCompatActivity() {

    private lateinit var etMobile: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var tvStatus: TextView

    private lateinit var deviceBindingManager: DeviceBindingManager
    private lateinit var simBindingManager: SimBindingManager

    private val PERMISSION_REQUEST_CODE = 100
    private var smsReceiver: BroadcastReceiver? = null

    private lateinit var smsConsentHelper: SmsConsentHelper
    private var isUsingSmsConsent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        Log.d("LIFECYCLE", "🔵 LoginActivity onCreate")

        deviceBindingManager = DeviceBindingManager(this)
        simBindingManager = SimBindingManager(this)

        etMobile = findViewById(R.id.etMobile)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        tvStatus = findViewById(R.id.tvLoginStatus)

        btnLogin.setOnClickListener { startLoginFlow() }

        checkPermissions()
        setupSmsRetriever()

        Log.d("LIFECYCLE", "✅ LoginActivity initialized")
    }

    private fun startLoginFlow() {
        Log.d("FLOW_STEPS", "═══════════════════════════════════════════════════════════════")
        Log.d("FLOW_STEPS", "🚀 STARTING LOGIN FLOW")
        Log.d("FLOW_STEPS", "═══════════════════════════════════════════════════════════════")

        val mobile = etMobile.text.toString().trim()
        val password = etPassword.text.toString().trim()

        Log.d("FLOW_STEPS", "📝 Step 1: User Input")
        Log.d("FLOW_STEPS", "   Mobile Number: $mobile")
        Log.d("FLOW_STEPS", "   Password: ${"*".repeat(password.length)} (hidden)")

        // Validation
        if (mobile.isEmpty() || mobile.length < 10) {
            Log.e("FLOW_STEPS", "❌ Validation Failed: Invalid mobile number (length: ${mobile.length})")
            Toast.makeText(this, "Enter valid mobile number", Toast.LENGTH_SHORT).show()
            return
        }
        if (password.isEmpty()) {
            Log.e("FLOW_STEPS", "❌ Validation Failed: Password empty")
            Toast.makeText(this, "Enter password", Toast.LENGTH_SHORT).show()
            return
        }
        Log.d("FLOW_STEPS", "✅ Validation Passed")

        // Step 1: Check SIM presence
        Log.d("FLOW_STEPS", "📡 Step 2: Checking SIM Presence")

        // Log SIM details
        simBindingManager.logSimDetails()

        if (!isSimPresent()) {
            tvStatus.text = "❌ No SIM card detected"
            Log.e("FLOW_STEPS", "❌ SIM Check Failed: No SIM card detected")
            Log.e("FLOW_STEPS", "   SIM State: ${simBindingManager.getSimStateString()}")
            Toast.makeText(this, "No SIM card. Please insert SIM.", Toast.LENGTH_LONG).show()
            return
        }
        Log.d("FLOW_STEPS", "✅ SIM Check Passed: SIM card is present and ready")
        Log.d("FLOW_STEPS", "   SIM Operator: ${simBindingManager.getSimOperatorName()}")
        Log.d("FLOW_STEPS", "   SIM Operator Code: ${simBindingManager.getSimOperatorCode()}")

        // Step 2: Send OTP
        Log.d("FLOW_STEPS", "📨 Step 3: Sending OTP to $mobile")
        tvStatus.text = "Sending OTP to $mobile..."
        sendOtp(mobile) { success ->
            if (success) {
                Log.d("FLOW_STEPS", "✅ OTP Sent Successfully to $mobile")
                Log.d("FLOW_STEPS", "   📲 OTP will be auto-read by SMS Retriever API")
                tvStatus.text = "OTP sent. Auto‑read enabled."
            } else {
                Log.e("FLOW_STEPS", "❌ Failed to send OTP to $mobile")
                tvStatus.text = "Failed to send OTP"
            }
        }
    }

    private fun isSimPresent(): Boolean {
        if (!simBindingManager.hasPhonePermission()) {
            Log.w("FLOW_STEPS", "⚠️ Cannot check SIM: READ_PHONE_STATE permission not granted")
            return false
        }
        val tm = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        val state = tm.simState
        Log.d("FLOW_STEPS", "   SIM State Code: $state (${simBindingManager.getSimStateString()})")
        return state == TelephonyManager.SIM_STATE_READY
    }

    private fun sendOtp(mobile: String, callback: (Boolean) -> Unit) {
        Log.d("API_CALL", "📤 Sending OTP Request to Backend")
        Log.d("API_CALL", "   Endpoint: POST /api/send-otp")
        Log.d("API_CALL", "   Request Body: {\"phoneNumber\":\"$mobile\"}")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.sendOtp(SendOtpRequest(mobile))
                withContext(Dispatchers.Main) {
                    Log.d("API_CALL", "📥 OTP Response Received")
                    Log.d("API_CALL", "   Success: ${response.success}")
                    Log.d("API_CALL", "   Message: ${response.message}")
                    Log.d("API_CALL", "   OTP: ${response.otp} (mock)")

                    if (response.success) {
                        Log.d("FLOW_STEPS", "✅ OTP API call successful")
                        callback(true)
                    } else {
                        Log.e("FLOW_STEPS", "❌ OTP API call failed: ${response.message}")
                        callback(false)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e("API_CALL", "💥 OTP API Exception: ${e.message}")
                    Log.e("FLOW_STEPS", "❌ OTP send error: ${e.message}")
                    callback(false)
                }
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun setupSmsRetriever() {
        Log.d("SMS_RETRIEVER", "🔧 Setting up SMS Retriever API")
        val client: SmsRetrieverClient = SmsRetriever.getClient(this)
        client.startSmsRetriever().addOnSuccessListener {
            Log.d("SMS_RETRIEVER", "✅ SMS Retriever started successfully")
            Log.d("SMS_RETRIEVER", "   Listening for incoming OTP messages")
        }.addOnFailureListener {
            Log.e("SMS_RETRIEVER", "❌ SMS Retriever failed to start: ${it.message}")
            Log.d("SMS_RETRIEVER", "   Falling back to manual OTP entry")
            showManualOtpDialog()
        }

        smsReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (SmsRetriever.SMS_RETRIEVED_ACTION == intent.action) {
                    Log.d("SMS_RETRIEVER", "📨 SMS message intercepted")
                    val extras = intent.extras
                    val status = extras?.get(SmsRetriever.EXTRA_STATUS) as Status
                    when (status.statusCode) {
                        CommonStatusCodes.SUCCESS -> {
                            Log.d("SMS_RETRIEVER", "✅ SMS retrieval successful")
                            val message = extras.getString(SmsRetriever.EXTRA_SMS_MESSAGE)
                            Log.d("SMS_RETRIEVER", "   Raw Message: $message")
                            val otp = extractOtpFromMessage(message)
                            if (!otp.isNullOrEmpty()) {
                                Log.d("SMS_RETRIEVER", "   Extracted OTP: $otp")
                                showOtpAndVerify(otp)
                            } else {
                                Log.w("SMS_RETRIEVER", "⚠️ Could not extract OTP from message")
                                showManualOtpDialog()
                            }
                        }
                        CommonStatusCodes.TIMEOUT -> {
                            Log.w("SMS_RETRIEVER", "⏰ SMS retriever timeout - no OTP received")
                            showManualOtpDialog()
                        }
                    }
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(smsReceiver, IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION), RECEIVER_EXPORTED)
            Log.d("SMS_RETRIEVER", "   Registered receiver with Android 13+ flag")
        } else {
            registerReceiver(smsReceiver, IntentFilter(SmsRetriever.SMS_RETRIEVED_ACTION))
            Log.d("SMS_RETRIEVER", "   Registered receiver for Android 12-")
        }
    }

    private fun extractOtpFromMessage(message: String?): String? {
        val pattern = Regex("\\b\\d{6}\\b")
        val otp = pattern.find(message.orEmpty())?.value
        Log.d("SMS_RETRIEVER", "   OTP extraction result: ${otp ?: "null"}")
        return otp
    }

    private fun showOtpAndVerify(otp: String) {
        val mobile = etMobile.text.toString().trim()
        Log.d("FLOW_STEPS", "🔐 Step 4: OTP Received")
        Log.d("FLOW_STEPS", "   Phone Number: $mobile")
        Log.d("FLOW_STEPS", "   OTP Value: $otp")
        Log.d("FLOW_STEPS", "   Source: Auto-read from SMS")
        tvStatus.text = "OTP received: $otp. Verifying..."
        verifyOtpAndLogin(mobile, otp)
    }

    private fun showManualOtpDialog() {
        val mobile = etMobile.text.toString().trim()
        Log.d("FLOW_STEPS", "📱 Step 4 (Fallback): Showing manual OTP dialog")
        Log.d("FLOW_STEPS", "   User will enter OTP manually")
        OtpDialog(this, mobile) { otp ->
            verifyOtpAndLogin(mobile, otp)
        }.show()
    }

    private fun verifyOtpAndLogin(mobile: String, otp: String) {
        Log.d("FLOW_STEPS", "═══════════════════════════════════════════════════════════════")
        Log.d("FLOW_STEPS", "🔐 Step 5: Verifying OTP and Checking Bindings")
        Log.d("FLOW_STEPS", "═══════════════════════════════════════════════════════════════")

        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""
        val userId = "user_${mobile}"

        Log.d("FLOW_STEPS", "📱 Device Information:")
        Log.d("FLOW_STEPS", "   Device Hash: $deviceHash")
        Log.d("FLOW_STEPS", "   Device Hash (short): ${deviceHash.take(32)}...")

        Log.d("FLOW_STEPS", "📇 SIM Information:")
        Log.d("FLOW_STEPS", "   SIM Hash: $simHash")
        Log.d("FLOW_STEPS", "   SIM Hash (short): ${simHash.take(32)}...")
        Log.d("FLOW_STEPS", "   SIM Operator: $simOperator")

        Log.d("FLOW_STEPS", "👤 User Information:")
        Log.d("FLOW_STEPS", "   User ID: $userId")
        Log.d("FLOW_STEPS", "   Mobile Number: $mobile")
        Log.d("FLOW_STEPS", "   OTP: $otp")

        Log.d("FLOW_STEPS", "🌐 Step 6: Calling Backend API - POST /api/verify-login")
        Log.d("API_CALL", "📤 Request: POST /api/verify-login")
        Log.d("API_CALL", "   Body: {\"userId\":\"$userId\",\"deviceHash\":\"${deviceHash.take(32)}...\",\"mobileNumber\":\"$mobile\",\"simHash\":\"${simHash.take(32)}...\",\"otp\":\"$otp\",\"simOperator\":\"$simOperator\"}")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.verifyLogin(
                    VerifyLoginRequest(
                        userId = userId,
                        deviceHash = deviceHash,
                        mobileNumber = mobile,
                        simHash = simHash,
                        otp = otp,
                        simOperator = simOperator
                    )
                )
                withContext(Dispatchers.Main) {
                    Log.d("API_CALL", "📥 Response: POST /api/verify-login")
                    Log.d("API_CALL", "   Status Code: 200 OK")
                    Log.d("API_CALL", "   Body: {\"success\":${response.success},\"isRegistered\":${response.isRegistered},\"deviceMatch\":${response.deviceMatch},\"simMatch\":${response.simMatch}}")

                    Log.d("FLOW_STEPS", "📥 Backend Response Received:")
                    Log.d("FLOW_STEPS", "   Success: ${response.success}")
                    Log.d("FLOW_STEPS", "   Is Registered: ${response.isRegistered}")
                    Log.d("FLOW_STEPS", "   Device Match: ${response.deviceMatch}")
                    Log.d("FLOW_STEPS", "   SIM Match: ${response.simMatch}")

                    if (!response.success) {
                        Log.e("FLOW_STEPS", "❌ OTP verification failed on backend")
                        tvStatus.text = "OTP verification failed"
                        return@withContext
                    }
                    if (!response.isRegistered) {
                        Log.d("FLOW_STEPS", "🆕 New User Detected - No existing binding found")
                        Log.d("FLOW_STEPS", "   This is first time login for this mobile number")
                        Log.d("FLOW_STEPS", "Step 7: Registering new binding...")
                        registerBinding(userId, deviceHash, simHash, mobile, simOperator)
                    } else {
                        Log.d("FLOW_STEPS", "👤 Existing User Detected - Checking bindings")
                        when {
                            response.deviceMatch && response.simMatch -> {
                                Log.d("FLOW_STEPS", "✅✅ LOGIN SUCCESS - Device and SIM both match!")
                                Log.d("FLOW_STEPS", "   Device: ✅ Verified (hash matches stored value)")
                                Log.d("FLOW_STEPS", "   SIM: ✅ Verified (mobile number matches stored value)")
                                tvStatus.text = "✅ Login successful!"
                                startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                                finish()
                            }
                            !response.deviceMatch && !response.simMatch -> {
                                Log.w("FLOW_STEPS", "⚠️⚠️ COMPLETE MISMATCH - Both Device and SIM changed!")
                                Log.w("FLOW_STEPS", "   Device: ❌ Mismatch (device hash different)")
                                Log.w("FLOW_STEPS", "   SIM: ❌ Mismatch (mobile number different)")
                                Log.w("FLOW_STEPS", "   Action: Requiring full re-registration")
                                showFullReRegistrationDialog()
                            }
                            !response.deviceMatch -> {
                                Log.w("FLOW_STEPS", "⚠️ DEVICE MISMATCH - Device changed but SIM matches")
                                Log.w("FLOW_STEPS", "   Device: ❌ Mismatch (New device detected)")
                                Log.w("FLOW_STEPS", "   Current Device Hash: $deviceHash")
                                Log.w("FLOW_STEPS", "   SIM: ✅ Verified (Same mobile number)")
                                Log.w("FLOW_STEPS", "   Action: Re-binding device")
                                showDeviceReBindingDialog(userId, mobile, simHash, simOperator)
                            }
                            !response.simMatch -> {
                                Log.w("FLOW_STEPS", "⚠️ SIM MISMATCH - SIM changed but device matches")
                                Log.w("FLOW_STEPS", "   Device: ✅ Verified")
                                Log.w("FLOW_STEPS", "   SIM: ❌ Mismatch (Different SIM/number detected)")
                                Log.w("FLOW_STEPS", "   Mobile Number: $mobile")
                                Log.w("FLOW_STEPS", "   Action: Re-binding SIM")
                                showSimReBindingDialog(userId, deviceHash, mobile, simHash, simOperator)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e("API_CALL", "💥 Exception: ${e.message}")
                    Log.e("FLOW_STEPS", "💥 Exception during verification: ${e.message}")
                    Log.e("FLOW_STEPS", "   Stack trace: ${e.stackTraceToString().take(200)}")
                    tvStatus.text = "Server error"
                }
            }
        }
    }

    private fun registerBinding(userId: String, deviceHash: String, simHash: String, mobile: String, simOperator: String) {
        Log.d("FLOW_STEPS", "═══════════════════════════════════════════════════════════════")
        Log.d("FLOW_STEPS", "📝 Step 7: Registering New Binding on Backend")
        Log.d("FLOW_STEPS", "═══════════════════════════════════════════════════════════════")
        Log.d("FLOW_STEPS", "   User ID: $userId")
        Log.d("FLOW_STEPS", "   Device Hash (short): ${deviceHash.take(32)}...")
        Log.d("FLOW_STEPS", "   SIM Hash (short): ${simHash.take(32)}...")
        Log.d("FLOW_STEPS", "   Mobile Number: $mobile")
        Log.d("FLOW_STEPS", "   SIM Operator: $simOperator")

        Log.d("API_CALL", "📤 Request: POST /api/register-binding")
        Log.d("API_CALL", "   Body: {\"userId\":\"$userId\",\"deviceHash\":\"${deviceHash.take(32)}...\",\"simHash\":\"${simHash.take(32)}...\",\"mobileNumber\":\"$mobile\",\"simOperator\":\"$simOperator\"}")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.registerBinding(
                    RegisterBindingRequest(
                        userId = userId,
                        deviceHash = deviceHash,
                        simHash = simHash,
                        mobileNumber = mobile,
                        simOperator = simOperator,
                        phoneNumber = mobile
                    )
                )
                withContext(Dispatchers.Main) {
                    Log.d("API_CALL", "📥 Response: POST /api/register-binding")
                    Log.d("API_CALL", "   Success: ${response.success}")
                    Log.d("API_CALL", "   Message: ${response.message}")

                    if (response.success) {
                        Log.d("FLOW_STEPS", "✅✅ REGISTRATION SUCCESSFUL!")
                        Log.d("FLOW_STEPS", "   Device and SIM have been bound to user account")
                        Log.d("FLOW_STEPS", "   Device Hash stored: ${deviceHash.take(32)}...")
                        Log.d("FLOW_STEPS", "   Mobile Number stored: $mobile")
                        tvStatus.text = "Account created! Please login again."
                        Toast.makeText(this@LoginActivity, "Registration complete. Please login.", Toast.LENGTH_LONG).show()
                        etMobile.setText("")
                        etPassword.setText("")
                        tvStatus.text = ""
                    } else {
                        Log.e("FLOW_STEPS", "❌ Registration Failed: ${response.message}")
                        tvStatus.text = "Registration failed"
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e("FLOW_STEPS", "💥 Registration error: ${e.message}")
                }
            }
        }
    }

    private fun showDeviceReBindingDialog(userId: String, mobile: String, simHash: String, simOperator: String) {
        Log.d("DIALOG", "📱 Showing Device Change Dialog")
        AlertDialog.Builder(this)
            .setTitle("Device Changed")
            .setMessage("This device is not recognized. We will send an OTP to verify and re‑bind.")
            .setPositiveButton("Continue") { _, _ ->
                Log.d("DIALOG", "User accepted device re-binding")
                sendOtp(mobile) { success ->
                    if (success) {
                        OtpDialog(this, mobile) { otp ->
                            Log.d("FLOW_STEPS", "🔄 Device Re-binding: OTP verified, updating device hash")
                            CoroutineScope(Dispatchers.IO).launch {
                                val verifyResponse = ApiClient.api.verifyOtp(VerifyOtpRequest(mobile, otp))
                                if (verifyResponse.success) {
                                    val deviceHash = deviceBindingManager.generateDeviceFingerprint()
                                    Log.d("FLOW_STEPS", "   New Device Hash: $deviceHash")
                                    val response = ApiClient.api.registerBinding(
                                        RegisterBindingRequest(
                                            userId, deviceHash, simHash, mobile, simOperator, mobile
                                        )
                                    )
                                    withContext(Dispatchers.Main) {
                                        if (response.success) {
                                            Log.d("FLOW_STEPS", "✅ Device re‑bound successfully")
                                            tvStatus.text = "Device updated. Please login again."
                                        } else {
                                            Log.e("FLOW_STEPS", "❌ Device re-binding failed")
                                            tvStatus.text = "Re-binding failed"
                                        }
                                    }
                                } else {
                                    withContext(Dispatchers.Main) {
                                        Log.e("FLOW_STEPS", "❌ OTP verification failed for device re-binding")
                                        Toast.makeText(this@LoginActivity, "OTP invalid", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }.show()
                    }
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                Log.d("DIALOG", "User cancelled device re-binding")
            }
            .show()
    }

    private fun showSimReBindingDialog(userId: String, deviceHash: String, newMobile: String, simHash: String, simOperator: String) {
        Log.d("DIALOG", "📱 Showing SIM Change Dialog")
        AlertDialog.Builder(this)
            .setTitle("SIM Changed")
            .setMessage("A different SIM or operator was detected. We will send an OTP to the new number and update your account.")
            .setPositiveButton("Continue") { _, _ ->
                Log.d("DIALOG", "User accepted SIM re-binding")
                Log.d("FLOW_STEPS", "   New Mobile Number: $newMobile")
                sendOtp(newMobile) { success ->
                    if (success) {
                        OtpDialog(this, newMobile) { otp ->
                            Log.d("FLOW_STEPS", "🔄 SIM Re-binding: OTP verified, updating mobile number")
                            CoroutineScope(Dispatchers.IO).launch {
                                val verifyResponse = ApiClient.api.verifyOtp(VerifyOtpRequest(newMobile, otp))
                                if (verifyResponse.success) {
                                    val response = ApiClient.api.registerBinding(
                                        RegisterBindingRequest(
                                            userId, deviceHash, simHash, newMobile, simOperator, newMobile
                                        )
                                    )
                                    withContext(Dispatchers.Main) {
                                        if (response.success) {
                                            Log.d("FLOW_STEPS", "✅ SIM re‑bound to new number: $newMobile")
                                            tvStatus.text = "SIM updated. Please login again."
                                        } else {
                                            Log.e("FLOW_STEPS", "❌ SIM re-binding failed")
                                            tvStatus.text = "SIM update failed"
                                        }
                                    }
                                } else {
                                    withContext(Dispatchers.Main) {
                                        Log.e("FLOW_STEPS", "❌ OTP verification failed for SIM re-binding")
                                        Toast.makeText(this@LoginActivity, "OTP invalid", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }.show()
                    }
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                Log.d("DIALOG", "User cancelled SIM re-binding")
            }
            .show()
    }

    private fun showFullReRegistrationDialog() {
        Log.d("DIALOG", "📱 Showing Complete Mismatch Dialog")
        AlertDialog.Builder(this)
            .setTitle("Complete Mismatch")
            .setMessage("Both device and SIM are new. Please register as a new user.")
            .setPositiveButton("OK") { _, _ ->
                Log.d("DIALOG", "User acknowledged complete mismatch")
            }
            .show()
    }

    private fun checkPermissions() {
        Log.d("PERMISSION", "🔐 Checking READ_PHONE_STATE permission")
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED) {
            Log.d("PERMISSION", "⚠️ Permission not granted, requesting...")
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_PHONE_STATE), PERMISSION_REQUEST_CODE)
        } else {
            Log.d("PERMISSION", "✅ Permission already granted")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            Log.d("PERMISSION", "✅ READ_PHONE_STATE permission granted by user")
            Log.d("FLOW_STEPS", "Permission granted, SIM details can now be accessed")
        } else {
            Log.e("PERMISSION", "❌ READ_PHONE_STATE permission denied")
            Log.e("FLOW_STEPS", "SIM binding will not work without permission")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        smsReceiver?.let {
            unregisterReceiver(it)
            Log.d("LIFECYCLE", "SMS Receiver unregistered")
        }
        Log.d("LIFECYCLE", "LoginActivity destroyed")
    }
}