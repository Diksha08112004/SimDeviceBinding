
package com.example.devicesimbindingdemo

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.*

class OtpDialog(
    context: Context,
    private val phoneNumber: String,
    private val onOtpVerified: (String) -> Unit   // ← now passes the OTP string
) : Dialog(context) {

    private lateinit var etOtp: EditText
    private lateinit var btnVerify: Button
    private var timeLeft = 60

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_otp)

        etOtp = findViewById(R.id.etOtp)
        btnVerify = findViewById(R.id.btnVerify)
        val tvTimer = findViewById<TextView>(R.id.tvTimer)
        val tvResend = findViewById<TextView>(R.id.tvResend)

        sendOtp()

        btnVerify.setOnClickListener {
            val otp = etOtp.text.toString()
            if (otp.length == 6) verifyOtp(otp)
            else Toast.makeText(context, "Enter 6-digit OTP", Toast.LENGTH_SHORT).show()
        }

        tvResend.setOnClickListener {
            if (timeLeft == 0) sendOtp()
        }

        startTimer(tvTimer, tvResend)
    }

    private fun sendOtp() {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.sendOtp(SendOtpRequest(phoneNumber))
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "OTP sent to $phoneNumber", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun verifyOtp(otp: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = ApiClient.api.verifyOtp(VerifyOtpRequest(phoneNumber, otp))
                withContext(Dispatchers.Main) {
                    if (response.success) {
                        Toast.makeText(context, "OTP Verified!", Toast.LENGTH_SHORT).show()
                        dismiss()
                        onOtpVerified(otp)   // ← pass the verified OTP back
                    } else {
                        Toast.makeText(context, response.message, Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun startTimer(tvTimer: TextView, tvResend: TextView) {
        timeLeft = 60
        tvResend.isEnabled = false
        CoroutineScope(Dispatchers.Main).launch {
            while (timeLeft > 0) {
                tvTimer.text = "Resend in ${timeLeft}s"
                delay(1000)
                timeLeft--
            }
            tvTimer.text = "Resend OTP"
            tvResend.isEnabled = true
        }
    }
}
//package com.example.devicesimbindingdemo
//
//import android.app.Dialog
//import android.content.Context
//import android.os.Bundle
//import android.widget.Button
//import android.widget.EditText
//import android.widget.TextView
//import android.widget.Toast
//import kotlinx.coroutines.*
//
//class OtpDialog(
//    context: Context,
//    private val phoneNumber: String,
//    private val onOtpVerified: () -> Unit
//) : Dialog(context) {
//
//    private lateinit var etOtp: EditText
//    private lateinit var btnVerify: Button
//    private var timeLeft = 60
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        setContentView(R.layout.dialog_otp)
//
//        etOtp = findViewById(R.id.etOtp)
//        btnVerify = findViewById(R.id.btnVerify)
//        val tvTimer = findViewById<TextView>(R.id.tvTimer)
//        val tvResend = findViewById<TextView>(R.id.tvResend)
//
//        sendOtp()
//
//        btnVerify.setOnClickListener {
//            val otp = etOtp.text.toString()
//            if (otp.length == 6) verifyOtp(otp)
//            else Toast.makeText(context, "Enter 6-digit OTP", Toast.LENGTH_SHORT).show()
//        }
//
//        tvResend.setOnClickListener {
//            if (timeLeft == 0) sendOtp()
//        }
//
//        startTimer(tvTimer, tvResend)
//    }
//
//    private fun sendOtp() {
//        CoroutineScope(Dispatchers.IO).launch {
//            try {
//                val response = ApiClient.api.sendOtp(SendOtpRequest(phoneNumber))
//                withContext(Dispatchers.Main) {
//                    Toast.makeText(context, "OTP sent to $phoneNumber", Toast.LENGTH_SHORT).show()
//                }
//            } catch (e: Exception) {
//                withContext(Dispatchers.Main) {
//                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
//                }
//            }
//        }
//    }
//
//    private fun verifyOtp(otp: String) {
//        CoroutineScope(Dispatchers.IO).launch {
//            try {
//                val response = ApiClient.api.verifyOtp(VerifyOtpRequest(phoneNumber, otp))
//                withContext(Dispatchers.Main) {
//                    if (response.success) {
//                        Toast.makeText(context, "OTP Verified!", Toast.LENGTH_SHORT).show()
//                        dismiss()
//                        onOtpVerified()
//                    } else {
//                        Toast.makeText(context, response.message, Toast.LENGTH_SHORT).show()
//                    }
//                }
//            } catch (e: Exception) {
//                withContext(Dispatchers.Main) {
//                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
//                }
//            }
//        }
//    }
//
//    private fun startTimer(tvTimer: TextView, tvResend: TextView) {
//        timeLeft = 60
//        tvResend.isEnabled = false
//        CoroutineScope(Dispatchers.Main).launch {
//            while (timeLeft > 0) {
//                tvTimer.text = "Resend in ${timeLeft}s"
//                delay(1000)
//                timeLeft--
//            }
//            tvTimer.text = "Resend OTP"
//            tvResend.isEnabled = true
//        }
//    }
//}