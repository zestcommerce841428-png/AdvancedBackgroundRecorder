package com.example.advancedbackgroundrecorder

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.advancedbackgroundrecorder.database.AppDatabase
import com.example.advancedbackgroundrecorder.database.BackupFile
import com.example.advancedbackgroundrecorder.database.NonMediaData
import com.example.advancedbackgroundrecorder.network.ApiClient
import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class UploadWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    private val backupFileDao = AppDatabase.getDatabase(appContext).backupFileDao()
    private val apiService = ApiClient.apiService

    companion object {
        const val TAG = "UploadWorker"
        const val MAX_UPLOAD_ATTEMPTS = 5
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "Upload Worker started")

        // Upload media files
        backupFileDao.getPendingAndFailedUploads().collect { files ->
            files.forEach { file ->
                if (isStopped) return@collect
                uploadMediaFile(file)
            }
        }

        // Upload non-media data (Contacts, SMS, Call Logs)
        val nonMediaTypes = listOf("CONTACT", "SMS", "CALL_LOG")
        nonMediaTypes.forEach { type ->
            backupFileDao.getPendingAndFailedNonMediaUploads(type).collect { nonMediaItems ->
                nonMediaItems.forEach { item ->
                    if (isStopped) return@collect
                    uploadNonMediaItem(item)
                }
            }
        }

        Log.d(TAG, "Upload Worker finished")
        return Result.success()
    }

    private suspend fun uploadMediaFile(backupFile: BackupFile) {
        if (backupFile.uploadAttempts >= MAX_UPLOAD_ATTEMPTS) {
            Log.w(TAG, "Max upload attempts reached for ${backupFile.fileName}")
            // Optionally mark as permanently failed or notify user
            return
        }

        val file = File(backupFile.filePath)
        if (!file.exists()) {
            Log.e(TAG, "File not found for upload: ${backupFile.filePath}")
            backupFileDao.update(backupFile.copy(uploadStatus = "FAILED", uploadAttempts = backupFile.uploadAttempts + 1))
            return
        }

        val requestFile = file.asRequestBody(backupFile.mimeType.toMediaTypeOrNull())
        val filePart = MultipartBody.Part.createFormData("file", file.name, requestFile)

        val metadata = mapOf(
            "fileName" to backupFile.fileName,
            "mimeType" to backupFile.mimeType,
            "size" to backupFile.size,
            "checksum" to backupFile.checksum,
            "lastModified" to backupFile.lastModified
            // Add device ID and user ID here once authentication is implemented
        )
        val metadataPart = Gson().toJson(metadata).toRequestBody("application/json".toMediaTypeOrNull())

        try {
            backupFileDao.update(backupFile.copy(uploadStatus = "UPLOADING", uploadAttempts = backupFile.uploadAttempts + 1))
            val response = apiService.uploadFile(filePart, metadataPart)

            if (response.isSuccessful && response.body() != null) {
                val uploadResponse = response.body()!!
                // Verify checksum after upload if backend provides it
                if (uploadResponse.checksum == backupFile.checksum) {
                    backupFileDao.update(backupFile.copy(
                        uploadStatus = "UPLOADED",
                        cloudPath = uploadResponse.cloudPath
                    ))
                    Log.i(TAG, "Successfully uploaded ${backupFile.fileName}")
                } else {
                    Log.e(TAG, "Checksum mismatch for ${backupFile.fileName} after upload.")
                    backupFileDao.update(backupFile.copy(uploadStatus = "FAILED", lastUploadAttempt = System.currentTimeMillis()))
                }
            } else {
                Log.e(TAG, "Upload failed for ${backupFile.fileName}: ${response.errorBody()?.string()}")
                backupFileDao.update(backupFile.copy(uploadStatus = "FAILED", lastUploadAttempt = System.currentTimeMillis()))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during upload of ${backupFile.fileName}: ${e.message}")
            backupFileDao.update(backupFile.copy(uploadStatus = "FAILED", lastUploadAttempt = System.currentTimeMillis()))
        }
    }

    private suspend fun uploadNonMediaItem(nonMediaData: NonMediaData) {
        if (nonMediaData.uploadAttempts >= MAX_UPLOAD_ATTEMPTS) {
            Log.w(TAG, "Max upload attempts reached for ${nonMediaData.type} - ${nonMediaData.id}")
            return
        }

        // For non-media, the actual content (Contacts, SMS, Call Logs) needs to be extracted again
        // or passed as a serialized object. For now, we'll pass a dummy content and metadata.
        val content = when (nonMediaData.type) {
            "CONTACT" -> Gson().toJson(ContactScanner.getContactById(applicationContext, nonMediaData.id)) // Needs a getContactById
            "SMS" -> Gson().toJson(SmsScanner.getSmsById(applicationContext, nonMediaData.id)) // Needs a getSmsById
            "CALL_LOG" -> Gson().toJson(CallLogScanner.getCallLogById(applicationContext, nonMediaData.id)) // Needs a getCallLogById
            else -> "{}"
        }

        // Dummy file part for non-media data, assuming backend handles it differently or expects JSON body
        val requestBody = content.toRequestBody("application/json".toMediaTypeOrNull())
        val filePart = MultipartBody.Part.createFormData("file", nonMediaData.type + "_" + nonMediaData.id + ".json", requestBody)

        val metadata = mapOf(
            "type" to nonMediaData.type,
            "id" to nonMediaData.id,
            "contentHash" to nonMediaData.contentHash,
            "lastModified" to nonMediaData.lastModified
        )
        val metadataPart = Gson().toJson(metadata).toRequestBody("application/json".toMediaTypeOrNull())

        try {
            backupFileDao.updateNonMedia(nonMediaData.copy(uploadStatus = "UPLOADING", uploadAttempts = nonMediaData.uploadAttempts + 1))
            val response = apiService.uploadFile(filePart, metadataPart) // Re-using uploadFile for simplicity

            if (response.isSuccessful && response.body() != null) {
                val uploadResponse = response.body()!!
                if (uploadResponse.checksum == nonMediaData.contentHash) {
                    backupFileDao.updateNonMedia(nonMediaData.copy(
                        uploadStatus = "UPLOADED",
                        cloudPath = uploadResponse.cloudPath
                    ))
                    Log.i(TAG, "Successfully uploaded ${nonMediaData.type} - ${nonMediaData.id}")
                } else {
                    Log.e(TAG, "Checksum mismatch for ${nonMediaData.type} - ${nonMediaData.id} after upload.")
                    backupFileDao.updateNonMedia(nonMediaData.copy(uploadStatus = "FAILED", lastUploadAttempt = System.currentTimeMillis()))
                }
            } else {
                Log.e(TAG, "Upload failed for ${nonMediaData.type} - ${nonMediaData.id}: ${response.errorBody()?.string()}")
                backupFileDao.updateNonMedia(nonMediaData.copy(uploadStatus = "FAILED", lastUploadAttempt = System.currentTimeMillis()))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during upload of ${nonMediaData.type} - ${nonMediaData.id}: ${e.message}")
            backupFileDao.updateNonMedia(nonMediaData.copy(uploadStatus = "FAILED", lastUploadAttempt = System.currentTimeMillis()))
        }
    }
}