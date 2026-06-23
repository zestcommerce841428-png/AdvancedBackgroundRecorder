package com.example.advancedbackgroundrecorder.utils

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class MediaFile(
    val id: Long,
    val filePath: String,
    val fileName: String,
    val mimeType: String,
    val size: Long,
    val dateAdded: Long,
    val dateModified: Long
)

object MediaScanner {

    fun getMediaFiles(context: Context, mediaType: MediaType): List<MediaFile> {
        val mediaFiles = mutableListOf<MediaFile>()
        val collection: Uri = when (mediaType) {
            MediaType.IMAGE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            MediaType.VIDEO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            MediaType.AUDIO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
        }

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATA, // Deprecated, but useful for file path on older APIs
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED
        )

        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA)
            val displayNameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeTypeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val dateAddedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val dateModifiedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val filePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // On Android Q and above, DATA column is deprecated. Use URI to access file.
                    // Actual file path might not be directly accessible or needed for backup.
                    // For now, we'll construct a URI path. You might need to open an InputStream from this URI.
                    Uri.withAppendedPath(collection, id.toString()).toString()
                } else {
                    cursor.getString(dataColumn) // On older APIs, DATA column provides direct path
                }
                val fileName = cursor.getString(displayNameColumn)
                val mimeType = cursor.getString(mimeTypeColumn)
                val size = cursor.getLong(sizeColumn)
                val dateAdded = cursor.getLong(dateAddedColumn)
                val dateModified = cursor.getLong(dateModifiedColumn)

                if (filePath != null) {
                    mediaFiles.add(MediaFile(id, filePath, fileName, mimeType, size, dateAdded, dateModified))
                }
            }
        }
        return mediaFiles
    }
}

enum class MediaType {
    IMAGE,
    VIDEO,
    AUDIO
}