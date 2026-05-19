package com.example.devicesimbindingdemo

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

// ---------- Request/Response Models ----------
data class SendOtpRequest(val phoneNumber: String)
data class SendOtpResponse(val success: Boolean, val message: String, val otp: String? = null)

data class VerifyOtpRequest(val phoneNumber: String, val otp: String)
data class VerifyOtpResponse(val success: Boolean, val message: String)

data class RegisterBindingRequest(
    val userId: String,
    val deviceHash: String,
    val simHash: String,
    val simOperator: String,
    val phoneNumber: String
)

data class VerifyBindingRequest(
    val userId: String,
    val deviceHash: String,
    val simHash: String,
    val simOperator: String
)

data class VerifyBindingResponse(
    val success: Boolean,
    val message: String,
    val verified: Boolean = false,
    val needsRegistration: Boolean = false,
    val deviceMismatch: Boolean = false,
    val simMismatch: Boolean = false,
    val needsReAuth: Boolean = false
)

// ---------- API Service Interface ----------
interface ApiService {
    @POST("/api/send-otp")
    suspend fun sendOtp(@Body request: SendOtpRequest): SendOtpResponse

    @POST("/api/verify-otp")
    suspend fun verifyOtp(@Body request: VerifyOtpRequest): VerifyOtpResponse

    @POST("/api/register-binding")
    suspend fun registerBinding(@Body request: RegisterBindingRequest): SendOtpResponse

    @POST("/api/verify-binding")
    suspend fun verifyBinding(@Body request: VerifyBindingRequest): VerifyBindingResponse
}

// ---------- Retrofit Client ----------
object ApiClient {
    // For emulator use "http://10.0.2.2:3000/", for real device use your PC's IP
    //private const val BASE_URL = "http://10.0.2.2:3000/"
    private const val BASE_URL = "http://10.150.59.177:3000/"

    private val client = OkHttpClient.Builder()
        .addInterceptor(ApiLogger())
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val api: ApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(ApiService::class.java)
}