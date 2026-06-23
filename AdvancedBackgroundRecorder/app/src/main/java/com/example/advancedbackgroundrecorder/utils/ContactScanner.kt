package com.example.advancedbackgroundrecorder.utils

import android.content.Context
import android.provider.ContactsContract
import android.util.Log

data class Contact(
    val id: String,
    val displayName: String,
    val phoneNumbers: List<String>,
    val emails: List<String>,
    val lastUpdatedTimestamp: Long // Timestamp when contact was last updated
)

object ContactScanner {
    private const val TAG = "ContactScanner"

    fun getContacts(context: Context): List<Contact> {
        val contacts = mutableListOf<Contact>()
        val contentResolver = context.contentResolver

        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP // Requires READ_CONTACTS
        )

        contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndex(ContactsContract.Contacts._ID)
            val displayNameColumn = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val lastUpdatedColumn = cursor.getColumnIndex(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)

            while (cursor.moveToNext()) {
                val id = cursor.getString(idColumn)
                val displayName = cursor.getString(displayNameColumn)
                val lastUpdated = cursor.getLong(lastUpdatedColumn)

                val phoneNumbers = getPhoneNumbersForContact(context, id)
                val emails = getEmailsForContact(context, id)

                contacts.add(Contact(id, displayName, phoneNumbers, emails, lastUpdated))
            }
        } ?: run { Log.e(TAG, "Failed to query contacts") }

        return contacts
    }

    private fun getPhoneNumbersForContact(context: Context, contactId: String): List<String> {
        val phoneNumbers = mutableListOf<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            null,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID + " = ?",
            arrayOf(contactId),
            null
        )?.use { phoneCursor ->
            val numberColumn = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (phoneCursor.moveToNext()) {
                phoneNumbers.add(phoneCursor.getString(numberColumn))
            }
        }
        return phoneNumbers
    }

    private fun getEmailsForContact(context: Context, contactId: String): List<String> {
        val emails = mutableListOf<String>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
            null,
            ContactsContract.CommonDataKinds.Email.CONTACT_ID + " = ?",
            arrayOf(contactId),
            null
        )?.use { emailCursor ->
            val addressColumn = emailCursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            while (emailCursor.moveToNext()) {
                emails.add(emailCursor.getString(addressColumn))
            }
        }
        return emails
    }

    fun getContactById(context: Context, contactId: String): Contact? {
        val contentResolver = context.contentResolver
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP
        )
        val selection = "${ContactsContract.Contacts._ID} = ?"
        val selectionArgs = arrayOf(contactId)

        contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getString(cursor.getColumnIndex(ContactsContract.Contacts._ID))
                val displayName = cursor.getString(cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY))
                val lastUpdated = cursor.getLong(cursor.getColumnIndex(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP))

                val phoneNumbers = getPhoneNumbersForContact(context, id)
                val emails = getEmailsForContact(context, id)

                return Contact(id, displayName, phoneNumbers, emails, lastUpdated)
            }
        }
        Log.e(TAG, "Contact with ID $contactId not found.")
        return null
    }
}