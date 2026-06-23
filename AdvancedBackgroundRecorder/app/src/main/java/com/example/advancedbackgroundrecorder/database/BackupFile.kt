package com.example.advancedbackgroundrecorder.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "backup_files")
data class BackupFile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val filePath: String,
    val fileName: String,
    val mimeType: String,
    val size: Long,
    val lastModified: Long,
    val checksum: String,
    val uploadStatus: String, // e.g., "PENDING", "UPLOADING", "UPLOADED", "FAILED"
    val cloudPath: String? = null,
    val uploadAttempts: Int = 0,
    val lastUploadAttempt: Long? = null
)