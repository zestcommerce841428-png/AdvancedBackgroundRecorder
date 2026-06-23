package com.example.advancedbackgroundrecorder.utils

import android.content.Context
import android.provider.CallLog
import android.util.Log
import java.util.Date

data class CallRecord(
    val id: String,
    val number: String,
    val type: Int, // e.g., CallLog.Calls.INCOMING_TYPE, OUTGOING_TYPE
    val duration: Long,
    val date: Long,
    val name: String? // Contact name if available
)

object CallLogScanner {
    private const val TAG = "CallLogScanner"

    fun getCallLogs(context: Context): List<CallRecord> {
        val callRecords = mutableListOf<CallRecord>()
        val contentResolver = context.contentResolver

        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DURATION,
            CallLog.Calls.DATE,
            CallLog.Calls.CACHED_NAME // Contact name
        )

        contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            projection,
            null,
            null,
            "${CallLog.Calls.DATE} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(CallLog.Calls._ID)
            val numberColumn = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val typeColumn = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val durationColumn = cursor.getColumnIndex(CallLog.Calls.DURATION)
            val dateColumn = cursor.getColumnIndex(CallLog.Calls.DATE)
            val nameColumn = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)

            while (cursor.moveToNext()) {
                val id = cursor.getString(idColumn)
                val number = cursor.getString(numberColumn)
                val type = cursor.getInt(typeColumn)
                val duration = cursor.getLong(durationColumn)
                val date = cursor.getLong(dateColumn)
                val name = cursor.getString(nameColumn)

                callRecords.add(CallRecord(id, number, type, duration, date, name))
            }
        } ?: run { Log.e(TAG, "Failed to query call logs") }

        return callRecords
    }

    fun getCallLogById(context: Context, callLogId: String): CallRecord? {
        val contentResolver = context.contentResolver
        val uri = CallLog.Calls.CONTENT_URI
        val selection = "${CallLog.Calls._ID} = ?"
        val selectionArgs = arrayOf(callLogId)

        contentResolver.query(
            uri,
            null,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idColumn = cursor.getColumnIndex(CallLog.Calls._ID)
                val numberColumn = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeColumn = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val durationColumn = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val dateColumn = cursor.getColumnIndex(CallLog.Calls.DATE)
                val nameColumn = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)

                val id = cursor.getString(idColumn)
                val number = cursor.getString(numberColumn)
                val type = cursor.getInt(typeColumn)
                val duration = cursor.getLong(durationColumn)
                val date = cursor.getLong(dateColumn)
                val name = cursor.getString(nameColumn)

                return CallRecord(id, number, type, duration, date, name)
            }
        }
        Log.e(TAG, "Call Log with ID $callLogId not found.")
        return null
    }
}