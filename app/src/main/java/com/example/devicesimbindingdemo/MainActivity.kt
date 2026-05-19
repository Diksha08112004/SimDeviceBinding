package com.example.devicesimbindingdemo

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*

class MainActivity : AppCompatActivity() {

    private lateinit var deviceBindingManager: DeviceBindingManager
    private lateinit var simBindingManager: SimBindingManager
    private lateinit var biometricAuthManager: BiometricAuthManager

    private lateinit var tvDeviceStatus: TextView
    private lateinit var tvDeviceFingerprint: TextView
    private lateinit var tvSimStatus: TextView
    private lateinit var tvSimInfo: TextView
    private lateinit var tvVerificationResult: TextView
    private lateinit var etPhoneNumber: EditText

    private val PERMISSION_REQUEST_CODE = 100
    private val currentUserId = "user_123"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        Log.d("LIFECYCLE", "🔵 MainActivity onCreate")

        deviceBindingManager = DeviceBindingManager(this)
        simBindingManager = SimBindingManager(this)
        biometricAuthManager = BiometricAuthManager(this)

        initializeViews()
        setupClickListeners()
        checkPermissions()
        updateUI()
        verifyWithServer()

        Log.d("LIFECYCLE", "✅ MainActivity initialized")
    }

    private fun initializeViews() {
        tvDeviceStatus = findViewById(R.id.tvDeviceStatus)
        tvDeviceFingerprint = findViewById(R.id.tvDeviceFingerprint)
        tvSimStatus = findViewById(R.id.tvSimStatus)
        tvSimInfo = findViewById(R.id.tvSimInfo)
        tvVerificationResult = findViewById(R.id.tvVerificationResult)
        etPhoneNumber = findViewById(R.id.etPhoneNumber)
    }

    private fun setupClickListeners() {
        findViewById<Button>(R.id.btnBindDevice).setOnClickListener { startDeviceBinding() }
        findViewById<Button>(R.id.btnBindSim).setOnClickListener { startSimBinding() }
        findViewById<Button>(R.id.btnVerify).setOnClickListener { verifyWithServer() }
        findViewById<Button>(R.id.btnReset).setOnClickListener { resetAllBindings() }
    }

    private fun startDeviceBinding() {
        Log.d("BINDING_FLOW", "═══════════════════════════════════════════════════════════════")
        Log.d("BINDING_FLOW", "🔐 Starting DEVICE BINDING Process")
        Log.d("BINDING_FLOW", "═══════════════════════════════════════════════════════════════")

        val phoneNumber = etPhoneNumber.text.toString()
        Log.d("BINDING_FLOW", "📱 Phone Number: $phoneNumber")

        if (phoneNumber.isEmpty() || phoneNumber.length < 10) {
            Log.e("BINDING_FLOW", "❌ Invalid phone number (length: ${phoneNumber.length})")
            Toast.makeText(this, "Enter valid phone number", Toast.LENGTH_SHORT).show()
            return
        }

        // Log current device details before binding
        deviceBindingManager.logDeviceDetails()

        if (biometricAuthManager.isBiometricAvailable()) {
            Log.d("BINDING_FLOW", "🔐 Biometric authentication available, prompting user...")
            biometricAuthManager.authenticate(
                activity = this,
                title = "Verify Identity",
                onSuccess = {
                    Log.d("BINDING_FLOW", "✅ Biometric authentication successful")
                    showOtpDialog(phoneNumber) { otp -> registerDeviceOnServer(phoneNumber)
                    } },
                onFailure = {
                    Log.e("BINDING_FLOW", "❌ Biometric authentication failed")
                    Toast.makeText(this, "Authentication failed", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            Log.d("BINDING_FLOW", "🔓 Biometric not available, proceeding without authentication")
            showOtpDialog(phoneNumber) { otp -> registerDeviceOnServer(phoneNumber) }
        }
    }

    private fun registerDeviceOnServer(phoneNumber: String) {
        Log.d("BINDING_FLOW", "📤 Registering device on server...")

        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""

        Log.d("BINDING_FLOW", "   Device Hash: ${deviceHash.take(32)}...")
        Log.d("BINDING_FLOW", "   SIM Hash: ${simHash.take(32)}...")
        Log.d("BINDING_FLOW", "   SIM Operator: $simOperator")

        Log.d("API_CALL", "📤 Request: POST /api/register-binding")
        Log.d("API_CALL", "   Body: {\"userId\":\"$currentUserId\",\"deviceHash\":\"${deviceHash.take(32)}...\",\"simHash\":\"${simHash.take(32)}...\",\"mobileNumber\":\"$phoneNumber\",\"simOperator\":\"$simOperator\"}")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.registerBinding(
                    RegisterBindingRequest(
                        userId = currentUserId,
                        deviceHash = deviceHash,
                        simHash = simHash,
                        mobileNumber = phoneNumber,
                        simOperator = simOperator,
                        phoneNumber = phoneNumber
                    )
                )
                withContext(Dispatchers.Main) {
                    Log.d("API_CALL", "📥 Response: POST /api/register-binding")
                    Log.d("API_CALL", "   Success: ${response.success}")
                    Log.d("API_CALL", "   Message: ${response.message}")

                    if (response.success) {
                        deviceBindingManager.saveDeviceBinding(deviceHash)
                        simBindingManager.saveSimBinding(simHash, phoneNumber)
                        Log.d("BINDING_FLOW", "✅ Device & SIM registered on server successfully!")
                        Toast.makeText(this@MainActivity, "✅ Device & SIM registered on server!", Toast.LENGTH_LONG).show()
                        updateUI()
                        verifyWithServer()
                    } else {
                        Log.e("BINDING_FLOW", "❌ Registration failed: ${response.message}")
                        Toast.makeText(this@MainActivity, "Registration failed: ${response.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e("BINDING_FLOW", "💥 Server error: ${e.message}")
                    Toast.makeText(this@MainActivity, "Server error: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e("API", "registerBinding error", e)
                }
            }
        }
    }

    private fun startSimBinding() {
        Log.d("BINDING_FLOW", "═══════════════════════════════════════════════════════════════")
        Log.d("BINDING_FLOW", "📇 Starting SIM BINDING Process")
        Log.d("BINDING_FLOW", "═══════════════════════════════════════════════════════════════")

        if (!simBindingManager.hasPhonePermission()) {
            Log.e("BINDING_FLOW", "❌ Phone permission not granted")
            checkPermissions()
            return
        }

        val operator = simBindingManager.getSimOperatorName()
        if (operator.isNullOrEmpty()) {
            Log.e("BINDING_FLOW", "❌ No SIM detected")
            Toast.makeText(this, "No SIM detected", Toast.LENGTH_SHORT).show()
            return
        }

        Log.d("BINDING_FLOW", "📱 Current SIM Operator: $operator")
        simBindingManager.logSimDetails()

        val phoneNumber = etPhoneNumber.text.toString()
        if (phoneNumber.isEmpty() || phoneNumber.length < 10) {
            Log.e("BINDING_FLOW", "❌ Invalid phone number")
            Toast.makeText(this, "Enter phone number first", Toast.LENGTH_SHORT).show()
            return
        }

        Log.d("BINDING_FLOW", "📞 Phone Number for binding: $phoneNumber")

        biometricAuthManager.authenticate(
            activity = this,
            title = "Bind SIM: $operator",
            onSuccess = {
                Log.d("BINDING_FLOW", "✅ Biometric authentication successful")
                showOtpDialog(phoneNumber) { otp -> registerSimOnServer(phoneNumber)
                } }
        )
    }

    private fun registerSimOnServer(phoneNumber: String) {
        Log.d("BINDING_FLOW", "📤 Registering SIM on server...")

        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""

        Log.d("BINDING_FLOW", "   Device Hash: ${deviceHash.take(32)}...")
        Log.d("BINDING_FLOW", "   SIM Hash: ${simHash.take(32)}...")
        Log.d("BINDING_FLOW", "   SIM Operator: $simOperator")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.registerBinding(
                    RegisterBindingRequest(
                        userId = currentUserId,
                        deviceHash = deviceHash,
                        simHash = simHash,
                        mobileNumber = phoneNumber,
                        simOperator = simOperator,
                        phoneNumber = phoneNumber
                    )
                )
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        simBindingManager.saveSimBinding(simHash, phoneNumber)
                        Log.d("BINDING_FLOW", "✅ SIM registered on server successfully!")
                        Toast.makeText(this@MainActivity, "✅ SIM registered on server!", Toast.LENGTH_LONG).show()
                        updateUI()
                        verifyWithServer()
                    } else {
                        Log.e("BINDING_FLOW", "❌ SIM registration failed: ${response.message}")
                        Toast.makeText(this@MainActivity, "Failed: ${response.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e("BINDING_FLOW", "💥 Error: ${e.message}")
                    Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun verifyWithServer() {
        Log.d("VERIFY_FLOW", "═══════════════════════════════════════════════════════════════")
        Log.d("VERIFY_FLOW", "🔍 Starting VERIFICATION with Backend")
        Log.d("VERIFY_FLOW", "═══════════════════════════════════════════════════════════════")

        // Log current device and SIM before verification
        deviceBindingManager.logDeviceDetails()
        simBindingManager.logSimDetails()

        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""

        Log.d("VERIFY_FLOW", "📤 Verification Data:")
        Log.d("VERIFY_FLOW", "   Device Hash: ${deviceHash.take(32)}...")
        Log.d("VERIFY_FLOW", "   SIM Hash: ${simHash.take(32)}...")
        Log.d("VERIFY_FLOW", "   SIM Operator: $simOperator")

        Log.d("API_CALL", "📤 Request: POST /api/verify-binding")
        Log.d("API_CALL", "   Body: {\"userId\":\"$currentUserId\",\"deviceHash\":\"${deviceHash.take(32)}...\",\"simHash\":\"${simHash.take(32)}...\",\"simOperator\":\"$simOperator\"}")

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.verifyBinding(
                    VerifyBindingRequest(
                        userId = currentUserId,
                        deviceHash = deviceHash,
                        simHash = simHash,
                        simOperator = simOperator
                    )
                )
                withContext(Dispatchers.Main) {
                    Log.d("API_CALL", "📥 Response: POST /api/verify-binding")
                    Log.d("API_CALL", "   Status: ${response.message}")
                    Log.d("API_CALL", "   Verified: ${response.verified}")
                    Log.d("API_CALL", "   Device Mismatch: ${response.deviceMismatch}")
                    Log.d("API_CALL", "   SIM Mismatch: ${response.simMismatch}")

                    tvVerificationResult.text = response.message

                    Log.d("VERIFY_FLOW", "📥 Backend Response:")
                    Log.d("VERIFY_FLOW", "   Message: ${response.message}")
                    Log.d("VERIFY_FLOW", "   Verified: ${response.verified}")
                    Log.d("VERIFY_FLOW", "   Needs Registration: ${response.needsRegistration}")
                    Log.d("VERIFY_FLOW", "   Device Mismatch: ${response.deviceMismatch}")
                    Log.d("VERIFY_FLOW", "   SIM Mismatch: ${response.simMismatch}")

                    when {
                        response.needsRegistration -> {
                            Log.w("VERIFY_FLOW", "⚠️ No binding found on server")
                            Toast.makeText(this@MainActivity, "No binding found. Please register.", Toast.LENGTH_LONG).show()
                            showRegistrationDialog()
                        }
                        response.deviceMismatch && response.simMismatch -> {
                            Log.e("VERIFY_FLOW", "❌ UNAUTHORIZED: Both Device and SIM changed!")
                            Toast.makeText(this@MainActivity, "⚠️ UNAUTHORIZED: Device and SIM changed!", Toast.LENGTH_LONG).show()
                        }
                        response.deviceMismatch -> {
                            Log.w("VERIFY_FLOW", "⚠️ Device changed! Please re-register.")
                            Toast.makeText(this@MainActivity, "⚠️ Device changed! Please re-register.", Toast.LENGTH_LONG).show()
                        }
                        response.simMismatch -> {
                            Log.w("VERIFY_FLOW", "⚠️ SIM changed! Please re-verify.")
                            Toast.makeText(this@MainActivity, "⚠️ SIM changed! Please re-verify.", Toast.LENGTH_LONG).show()
                            showSimChangeDialog()
                        }
                        response.verified -> {
                            Log.d("VERIFY_FLOW", "✅ Verified with server!")
                            Toast.makeText(this@MainActivity, "✅ Verified with server!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Log.e("API_CALL", "💥 Exception: ${e.message}")
                    Log.e("VERIFY_FLOW", "💥 Server not reachable: ${e.message}")
                    tvVerificationResult.text = "Server not reachable: ${e.message}"
                    Toast.makeText(this@MainActivity, "Cannot connect to server. Check if backend is running.", Toast.LENGTH_LONG).show()
                    Log.e("API", "verifyBinding error", e)
                }
            }
        }
    }

    private fun showOtpDialog(phoneNumber: String, onOtpVerified: (String) -> Unit) {
        Log.d("DIALOG", "📱 Showing OTP dialog for $phoneNumber")
        OtpDialog(this, phoneNumber, onOtpVerified).show()
    }

    private fun showRegistrationDialog() {
        Log.d("DIALOG", "📱 Showing Registration Dialog")
        AlertDialog.Builder(this)
            .setTitle("Register Device")
            .setMessage("No binding found on server. Register now?")
            .setPositiveButton("Register") { _, _ ->
                Log.d("DIALOG", "User accepted registration")
                startDeviceBinding()
            }
            .setNegativeButton("Cancel") { _, _ ->
                Log.d("DIALOG", "User cancelled registration")
            }
            .show()
    }

    private fun showSimChangeDialog() {
        Log.d("DIALOG", "📱 Showing SIM Change Dialog")
        AlertDialog.Builder(this)
            .setTitle("⚠️ SIM Changed")
            .setMessage("New SIM detected! Re-verify to continue.")
            .setPositiveButton("Verify Now") { _, _ ->
                Log.d("DIALOG", "User accepted SIM re-verification")
                val phoneNumber = etPhoneNumber.text.toString()
                showOtpDialog(phoneNumber) { otp -> registerSimOnServer(phoneNumber) }
            }
            .setNegativeButton("Cancel") { _, _ ->
                Log.d("DIALOG", "User cancelled SIM re-verification")
            }
            .show()
    }

    private fun resetAllBindings() {
        Log.d("RESET", "🗑️ Resetting all bindings")
        deviceBindingManager.clearBinding()
        simBindingManager.clearBinding()
        Log.d("RESET", "✅ Local bindings cleared")
        Toast.makeText(this, "Local bindings cleared", Toast.LENGTH_SHORT).show()
        updateUI()
        tvVerificationResult.text = "Bindings reset locally"
        verifyWithServer()
    }

    private fun updateUI() {
        Log.d("UI", "🔄 Updating UI with current binding status")
        val bindingInfo = deviceBindingManager.getBindingInfo()
        if (bindingInfo.isBound) {
            tvDeviceStatus.text = "Status: ✓ BOUND"
            tvDeviceFingerprint.text = "Fingerprint: ${bindingInfo.deviceFingerprint?.take(32)}..."
            Log.d("UI", "   Device: BOUND (${bindingInfo.deviceFingerprint?.take(16)}...)")
        } else {
            tvDeviceStatus.text = "Status: ❌ NOT BOUND"
            tvDeviceFingerprint.text = "Fingerprint: --"
            Log.d("UI", "   Device: NOT BOUND")
        }

        val simBindingInfo = simBindingManager.getBindingInfo()
        if (simBindingInfo.isBound) {
            tvSimStatus.text = "Status: ✓ BOUND"
            tvSimInfo.text = "Operator: ${simBindingManager.getSimOperatorName() ?: "Unknown"}"
            Log.d("UI", "   SIM: BOUND (Operator: ${simBindingManager.getSimOperatorName()})")
        } else {
            tvSimStatus.text = "Status: ❌ NOT BOUND"
            tvSimInfo.text = "SIM Info: --"
            Log.d("UI", "   SIM: NOT BOUND")
        }
    }

    private fun checkPermissions() {
        Log.d("PERMISSION", "🔐 Checking READ_PHONE_STATE permission")
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED) {
            Log.d("PERMISSION", "⚠️ Permission not granted, requesting...")
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_PHONE_STATE),
                PERMISSION_REQUEST_CODE
            )
        } else {
            Log.d("PERMISSION", "✅ Permission already granted")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d("PERMISSION", "✅ Permission granted by user")
                Toast.makeText(this, "✅ Permission granted!", Toast.LENGTH_SHORT).show()
                updateUI()
            } else {
                Log.e("PERMISSION", "❌ Permission denied by user")
                Toast.makeText(this, "❌ Permission denied. SIM binding won't work.", Toast.LENGTH_LONG).show()
            }
        }
    }
}