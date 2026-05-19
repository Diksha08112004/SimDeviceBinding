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
    private val currentUserId = "user_123"  // In production, get from login

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        deviceBindingManager = DeviceBindingManager(this)
        simBindingManager = SimBindingManager(this)
        biometricAuthManager = BiometricAuthManager(this)

        initializeViews()
        setupClickListeners()
        checkPermissions()
        updateUI()
        verifyWithServer()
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
        val phoneNumber = etPhoneNumber.text.toString()
        if (phoneNumber.isEmpty() || phoneNumber.length < 10) {
            Toast.makeText(this, "Enter valid phone number", Toast.LENGTH_SHORT).show()
            return
        }

        if (biometricAuthManager.isBiometricAvailable()) {
            biometricAuthManager.authenticate(
                activity = this,
                title = "Verify Identity",
                onSuccess = { showOtpDialog(phoneNumber) { registerDeviceOnServer(phoneNumber) } },
                onFailure = { Toast.makeText(this, "Authentication failed", Toast.LENGTH_SHORT).show() }
            )
        } else {
            showOtpDialog(phoneNumber) { registerDeviceOnServer(phoneNumber) }
        }
    }

    private fun registerDeviceOnServer(phoneNumber: String) {
        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.registerBinding(
                    RegisterBindingRequest(
                        userId = currentUserId,
                        deviceHash = deviceHash,
                        simHash = simHash,
                        simOperator = simOperator,
                        phoneNumber = phoneNumber
                    )
                )
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        deviceBindingManager.saveDeviceBinding(deviceHash)
                        simBindingManager.saveSimBinding(simHash, phoneNumber)
                        Toast.makeText(this@MainActivity, "✅ Device & SIM registered on server!", Toast.LENGTH_LONG).show()
                        updateUI()
                        verifyWithServer()
                    } else {
                        Toast.makeText(this@MainActivity, "Registration failed: ${response.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Server error: ${e.message}", Toast.LENGTH_SHORT).show()
                    Log.e("API", "registerBinding error", e)
                }
            }
        }
    }

    private fun startSimBinding() {
        if (!simBindingManager.hasPhonePermission()) {
            checkPermissions()
            return
        }

        val operator = simBindingManager.getSimOperatorName()
        if (operator.isNullOrEmpty()) {
            Toast.makeText(this, "No SIM detected", Toast.LENGTH_SHORT).show()
            return
        }

        val phoneNumber = etPhoneNumber.text.toString()
        if (phoneNumber.isEmpty() || phoneNumber.length < 10) {
            Toast.makeText(this, "Enter phone number first", Toast.LENGTH_SHORT).show()
            return
        }

        biometricAuthManager.authenticate(
            activity = this,
            title = "Bind SIM: $operator",
            onSuccess = { showOtpDialog(phoneNumber) { registerSimOnServer(phoneNumber) } }
        )
    }

    private fun registerSimOnServer(phoneNumber: String) {
        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.registerBinding(
                    RegisterBindingRequest(
                        userId = currentUserId,
                        deviceHash = deviceHash,
                        simHash = simHash,
                        simOperator = simOperator,
                        phoneNumber = phoneNumber
                    )
                )
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        simBindingManager.saveSimBinding(simHash, phoneNumber)
                        Toast.makeText(this@MainActivity, "✅ SIM registered on server!", Toast.LENGTH_LONG).show()
                        updateUI()
                        verifyWithServer()
                    } else {
                        Toast.makeText(this@MainActivity, "Failed: ${response.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun verifyWithServer() {
        val deviceHash = deviceBindingManager.generateDeviceFingerprint()
        val simHash = simBindingManager.generateSimHash()
        val simOperator = simBindingManager.getSimOperatorName() ?: ""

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
                    tvVerificationResult.text = response.message

                    when {
                        response.needsRegistration -> {
                            Toast.makeText(this@MainActivity, "No binding found. Please register.", Toast.LENGTH_LONG).show()
                            showRegistrationDialog()
                        }
                        response.deviceMismatch && response.simMismatch -> {
                            Toast.makeText(this@MainActivity, "⚠️ UNAUTHORIZED: Device and SIM changed!", Toast.LENGTH_LONG).show()
                        }
                        response.deviceMismatch -> {
                            Toast.makeText(this@MainActivity, "⚠️ Device changed! Please re-register.", Toast.LENGTH_LONG).show()
                        }
                        response.simMismatch -> {
                            Toast.makeText(this@MainActivity, "⚠️ SIM changed! Please re-verify.", Toast.LENGTH_LONG).show()
                            showSimChangeDialog()
                        }
                        response.verified -> {
                            Toast.makeText(this@MainActivity, "✅ Verified with server!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    tvVerificationResult.text = "Server not reachable: ${e.message}"
                    Toast.makeText(this@MainActivity, "Cannot connect to server. Check if backend is running.", Toast.LENGTH_LONG).show()
                    Log.e("API", "verifyBinding error", e)
                }
            }
        }
    }

    private fun showOtpDialog(phoneNumber: String, onVerified: () -> Unit) {
        OtpDialog(this, phoneNumber, onVerified).show()
    }

    private fun showRegistrationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Register Device")
            .setMessage("No binding found on server. Register now?")
            .setPositiveButton("Register") { _, _ -> startDeviceBinding() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showSimChangeDialog() {
        AlertDialog.Builder(this)
            .setTitle("⚠️ SIM Changed")
            .setMessage("New SIM detected! Re-verify to continue.")
            .setPositiveButton("Verify Now") { _, _ ->
                val phoneNumber = etPhoneNumber.text.toString()
                showOtpDialog(phoneNumber) { registerSimOnServer(phoneNumber) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetAllBindings() {
        deviceBindingManager.clearBinding()
        simBindingManager.clearBinding()
        Toast.makeText(this, "Local bindings cleared", Toast.LENGTH_SHORT).show()
        updateUI()
        tvVerificationResult.text = "Bindings reset locally"
        verifyWithServer()
    }

    private fun updateUI() {
        val bindingInfo = deviceBindingManager.getBindingInfo()
        if (bindingInfo.isBound) {
            tvDeviceStatus.text = "Status: ✓ BOUND"
            tvDeviceFingerprint.text = "Fingerprint: ${bindingInfo.deviceFingerprint?.take(32)}..."
        } else {
            tvDeviceStatus.text = "Status: ❌ NOT BOUND"
            tvDeviceFingerprint.text = "Fingerprint: --"
        }

        val simBindingInfo = simBindingManager.getBindingInfo()
        if (simBindingInfo.isBound) {
            tvSimStatus.text = "Status: ✓ BOUND"
            tvSimInfo.text = "Operator: ${simBindingManager.getSimOperatorName() ?: "Unknown"}"
        } else {
            tvSimStatus.text = "Status: ❌ NOT BOUND"
            tvSimInfo.text = "SIM Info: --"
        }
    }

    private fun checkPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_PHONE_STATE),
                PERMISSION_REQUEST_CODE
            )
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
                Toast.makeText(this, "✅ Permission granted!", Toast.LENGTH_SHORT).show()
                updateUI()
            } else {
                Toast.makeText(this, "❌ Permission denied. SIM binding won't work.", Toast.LENGTH_LONG).show()
            }
        }
    }
}