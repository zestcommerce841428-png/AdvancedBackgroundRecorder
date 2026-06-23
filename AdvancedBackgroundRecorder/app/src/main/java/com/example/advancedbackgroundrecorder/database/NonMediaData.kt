package com.example.advancedbackgroundrecorder.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "non_media_data")
data class NonMediaData(
    @PrimaryKey val id: String, // e.g., Contact ID, SMS ID, Call Log ID
    val type: String, // e.g., "CONTACT", "SMS", "CALL_LOG"
    val contentHash: String, // Hash of the content to detect changes
    val lastModified: Long, // Timestamp of last modification/event
    val uploadStatus: String, // e.g., "PENDING", "UPLOADING", "UPLOADED", "FAILED"
    val cloudPath: String? = null, // Path in the cloud, if applicable
    val uploadAttempts: Int = 0,
    val lastUploadAttempt: Long? = null
)