package com.example.devicesimbindingdemo

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import java.io.IOException

class ApiLogger : Interceptor {

    companion object {
        private const val TAG = "API_LOGGER"
    }

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        // Log Request
        logRequest(request)

        val startTime = System.currentTimeMillis()
        val response = chain.proceed(request)
        val duration = System.currentTimeMillis() - startTime

        // Log Response
        logResponse(response, duration)

        return response
    }

    private fun logRequest(request: okhttp3.Request) {
        Log.d(TAG, "╔══════════════════════════════════════════════════════════════╗")
        Log.d(TAG, "║                      📤 API REQUEST                            ║")
        Log.d(TAG, "╠══════════════════════════════════════════════════════════════╣")
        Log.d(TAG, "║ Method      : ${request.method}")
        Log.d(TAG, "║ URL         : ${request.url}")
        Log.d(TAG, "║ Headers     : ${request.headers}")

        request.body?.let { body ->
            val buffer = Buffer()
            body.writeTo(buffer)
            val bodyString = buffer.readUtf8()
            Log.d(TAG, "║ Body        : $bodyString")
        }

        Log.d(TAG, "╚══════════════════════════════════════════════════════════════╝")
    }

    private fun logResponse(response: Response, duration: Long) {
        Log.d(TAG, "╔══════════════════════════════════════════════════════════════╗")
        Log.d(TAG, "║                      📥 API RESPONSE                          ║")
        Log.d(TAG, "╠══════════════════════════════════════════════════════════════╣")
        Log.d(TAG, "║ Code        : ${response.code} (${response.message})")
        Log.d(TAG, "║ Duration    : ${duration}ms")
        Log.d(TAG, "║ URL         : ${response.request.url}")

        val responseBody = response.peekBody(Long.MAX_VALUE)
        val bodyString = responseBody.string()
        if (bodyString.isNotEmpty()) {
            Log.d(TAG, "║ Body        : $bodyString")
        } else {
            Log.d(TAG, "║ Body        : (empty)")
        }

        Log.d(TAG, "╚══════════════════════════════════════════════════════════════╝")
    }
}