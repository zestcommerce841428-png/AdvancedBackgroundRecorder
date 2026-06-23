package com.example.advancedbackgroundrecorder.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

// Placeholder data classes for API requests and responses
data class AuthRequest(val username: String, val password: String)
data class AuthResponse(val token: String, val refreshToken: String, val deviceId: String? = null)
data class DeviceRegisterRequest(val deviceName: String, val deviceModel: String, val androidVersion: String)
data class DeviceRegisterResponse(val deviceId: String)
data class UploadResponse(val cloudPath: String, val checksum: String)

interface ApiService {
    @POST("auth/login")
    suspend fun login(@Body request: AuthRequest): Response<AuthResponse>

    @POST("device/register")
    suspend fun registerDevice(@Body request: DeviceRegisterRequest): Response<DeviceRegisterResponse>

    @Multipart
    @POST("upload/file")
    suspend fun uploadFile(
        @Part file: MultipartBody.Part,
        @Part("metadata") metadata: RequestBody
    ): Response<UploadResponse>

    @GET("file/{deviceId}/{cloudPath}")
    suspend fun downloadFile(
        @Path("deviceId") deviceId: String,
        @Path("cloudPath") cloudPath: String
    ): Response<okhttp3.ResponseBody>

    // Add more API endpoints as needed for metadata, device health, etc.
}