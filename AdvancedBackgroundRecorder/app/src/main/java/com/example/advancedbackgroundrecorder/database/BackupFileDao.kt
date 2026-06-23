package com.example.advancedbackgroundrecorder.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupFileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(backupFile: BackupFile): Long

    @Update
    suspend fun update(backupFile: BackupFile)

    @Query("SELECT * FROM backup_files WHERE filePath = :filePath")
    suspend fun getByFilePath(filePath: String): BackupFile?

    @Query("SELECT * FROM backup_files WHERE uploadStatus = 'PENDING' OR uploadStatus = 'FAILED'")
    fun getPendingAndFailedUploads(): Flow<List<BackupFile>>

    @Query("DELETE FROM backup_files WHERE filePath = :filePath")
    suspend fun deleteByFilePath(filePath: String)

    @Query("SELECT COUNT(*) FROM backup_files WHERE uploadStatus = 'UPLOADED'")
    fun getUploadedFileCount(): Flow<Int>

    @Query("SELECT * FROM backup_files")
    fun getAllBackupFiles(): Flow<List<BackupFile>>

    // NonMediaData operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNonMedia(nonMediaData: NonMediaData): Long

    @Update
    suspend fun updateNonMedia(nonMediaData: NonMediaData)

    @Query("SELECT * FROM non_media_data WHERE id = :id AND type = :type")
    suspend fun getNonMediaByIdAndType(id: String, type: String): NonMediaData?

    @Query("SELECT * FROM non_media_data WHERE uploadStatus = 'PENDING' OR uploadStatus = 'FAILED' AND type = :type")
    fun getPendingAndFailedNonMediaUploads(type: String): Flow<List<NonMediaData>>

    @Query("DELETE FROM non_media_data WHERE id = :id AND type = :type")
    suspend fun deleteNonMediaByIdAndType(id: String, type: String)

    @Query("SELECT * FROM non_media_data")
    fun getAllNonMediaData(): Flow<List<NonMediaData>>
}