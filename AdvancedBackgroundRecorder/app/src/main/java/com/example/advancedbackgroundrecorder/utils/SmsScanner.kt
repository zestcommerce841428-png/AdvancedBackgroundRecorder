package com.example.advancedbackgroundrecorder.utils

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Log

data class SmsMessage(
    val id: String,
    val address: String,
    val body: String,
    val date: Long,
    val type: Int, // 1 for inbox, 2 for sent
    val threadId: String?,
    val read: Int // 0 for unread, 1 for read
)

object SmsScanner {
    private const val TAG = "SmsScanner"

    fun getSmsMessages(context: Context): List<SmsMessage> {
        val smsMessages = mutableListOf<SmsMessage>()
        val contentResolver = context.contentResolver

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.READ
        )

        // Query for all SMS messages (inbox and sent)
        val uri: Uri = Telephony.Sms.CONTENT_URI

        contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${Telephony.Sms.DATE} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(Telephony.Sms._ID)
            val addressColumn = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyColumn = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateColumn = cursor.getColumnIndex(Telephony.Sms.DATE)
            val typeColumn = cursor.getColumnIndex(Telephony.Sms.TYPE)
            val threadIdColumn = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
            val readColumn = cursor.getColumnIndex(Telephony.Sms.READ)

            while (cursor.moveToNext()) {
                val id = cursor.getString(idColumn)
                val address = cursor.getString(addressColumn)
                val body = cursor.getString(bodyColumn)
                val date = cursor.getLong(dateColumn)
                val type = cursor.getInt(typeColumn)
                val threadId = cursor.getString(threadIdColumn)
                val read = cursor.getInt(readColumn)

                smsMessages.add(SmsMessage(id, address, body, date, type, threadId, read))
            }
        } ?: run { Log.e(TAG, "Failed to query SMS messages") }

        return smsMessages
    }

    fun getSmsById(context: Context, smsId: String): SmsMessage? {
        val contentResolver = context.contentResolver
        val uri: Uri = Telephony.Sms.CONTENT_URI
        val selection = "${Telephony.Sms._ID} = ?"
        val selectionArgs = arrayOf(smsId)

        contentResolver.query(
            uri,
            null,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idColumn = cursor.getColumnIndex(Telephony.Sms._ID)
                val addressColumn = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                val bodyColumn = cursor.getColumnIndex(Telephony.Sms.BODY)
                val dateColumn = cursor.getColumnIndex(Telephony.Sms.DATE)
                val typeColumn = cursor.getColumnIndex(Telephony.Sms.TYPE)
                val threadIdColumn = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                val readColumn = cursor.getColumnIndex(Telephony.Sms.READ)

                val id = cursor.getString(idColumn)
                val address = cursor.getString(addressColumn)
                val body = cursor.getString(bodyColumn)
                val date = cursor.getLong(dateColumn)
                val type = cursor.getInt(typeColumn)
                val threadId = cursor.getString(threadIdColumn)
                val read = cursor.getInt(readColumn)

                return SmsMessage(id, address, body, date, type, threadId, read)
            }
        }
        Log.e(TAG, "SMS with ID $smsId not found.")
        return null
    }
}