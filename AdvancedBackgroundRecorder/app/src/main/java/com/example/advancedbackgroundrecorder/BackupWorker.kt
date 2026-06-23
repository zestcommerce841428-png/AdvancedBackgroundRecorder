import com.example.advancedbackgroundrecorder.database.NonMediaData
import com.example.advancedbackgroundrecorder.utils.CallLogScanner
import com.example.advancedbackgroundrecorder.utils.ContactScanner
import com.example.advancedbackgroundrecorder.utils.SmsScanner
import java.security.MessageDigest

class BackupWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {

    private val backupFileDao = AppDatabase.getDatabase(appContext).backupFileDao()

    companion object {
        const val TAG = "BackupWorker"
    }

    override suspend fun doWork(): Result {
        Log.d(TAG, "Backup Worker started")

        if (isStopped) return Result.success()

        // 1. Scan for new/modified media files
        val newMediaFiles = scanForNewMediaFiles()
        Log.d(TAG, "Found ${newMediaFiles.size} new/modified media files.")

        if (isStopped) return Result.success()

        // 2. Process Contacts, SMS, Call Logs
        scanForNewContacts()
        if (isStopped) return Result.success()
        scanForNewSms()
        if (isStopped) return Result.success()
        scanForNewCallLogs()
        if (isStopped) return Result.success()

        // 3. Enqueue uploads for pending files
        // This will be handled by a separate upload logic, triggered by changes in DB or another Worker.

        Log.d(TAG, "Backup Worker finished")

        // Enqueue UploadWorker to handle pending uploads
        val uploadWorkRequest = OneTimeWorkRequestBuilder<UploadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(UploadWorker.TAG)
            .build()
        WorkManager.getInstance(applicationContext).enqueue(uploadWorkRequest)

        return Result.success()
    }

    private suspend fun scanForNewMediaFiles(): List<BackupFile> = withContext(Dispatchers.IO) {
        val newFiles = mutableListOf<BackupFile>()
        val mediaTypes = listOf(MediaType.IMAGE, MediaType.VIDEO, MediaType.AUDIO)

        mediaTypes.forEach { mediaType ->
            val currentMedia = MediaScanner.getMediaFiles(applicationContext, mediaType)
            currentMedia.forEach { mediaFile ->
                val existingBackupFile = backupFileDao.getByFilePath(mediaFile.filePath)

                // For simplicity, we'll generate a checksum. In a real app, calculate a proper hash.
                val currentChecksum = generateChecksum(mediaFile.filePath)

                // Check if file is new or modified (different last modified or different checksum)
                if (existingBackupFile == null ||
                    existingBackupFile.lastModified < mediaFile.dateModified ||
                    existingBackupFile.checksum != currentChecksum) {

                    val backupFile = BackupFile(
                        filePath = mediaFile.filePath,
                        fileName = mediaFile.fileName,
                        mimeType = mediaFile.mimeType,
                        size = mediaFile.size,
                        lastModified = mediaFile.dateModified,
                        checksum = currentChecksum,
                        uploadStatus = "PENDING"
                    )

                    if (existingBackupFile == null) {
                        backupFileDao.insert(backupFile) // New file
                    } else {
                        backupFileDao.update(backupFile.copy(id = existingBackupFile.id)) // Modified file
                    }
                    newFiles.add(backupFile)
                }
            }
        }
        return@withContext newFiles
    }

    private suspend fun scanForNewContacts() = withContext(Dispatchers.IO) {
        val currentContacts = ContactScanner.getContacts(applicationContext)
        currentContacts.forEach { contact ->
            val contentHash = generateChecksum(contact.toString()) // Hash of contact details for change detection
            val existingNonMedia = backupFileDao.getNonMediaByIdAndType(contact.id, "CONTACT")

            if (existingNonMedia == null || existingNonMedia.contentHash != contentHash) {
                val nonMediaData = NonMediaData(
                    id = contact.id,
                    type = "CONTACT",
                    contentHash = contentHash,
                    lastModified = contact.lastUpdatedTimestamp,
                    uploadStatus = "PENDING"
                )
                if (existingNonMedia == null) {
                    backupFileDao.insertNonMedia(nonMediaData)
                } else {
                    backupFileDao.updateNonMedia(nonMediaData.copy(cloudPath = existingNonMedia.cloudPath))
                }
            }
        }
    }

    private suspend fun scanForNewSms() = withContext(Dispatchers.IO) {
        val currentSms = SmsScanner.getSmsMessages(applicationContext)
        currentSms.forEach { sms ->
            val contentHash = generateChecksum(sms.body + sms.address + sms.date)
            val existingNonMedia = backupFileDao.getNonMediaByIdAndType(sms.id, "SMS")

            if (existingNonMedia == null || existingNonMedia.contentHash != contentHash) {
                val nonMediaData = NonMediaData(
                    id = sms.id,
                    type = "SMS",
                    contentHash = contentHash,
                    lastModified = sms.date,
                    uploadStatus = "PENDING"
                )
                if (existingNonMedia == null) {
                    backupFileDao.insertNonMedia(nonMediaData)
                } else {
                    backupFileDao.updateNonMedia(nonMediaData.copy(cloudPath = existingNonMedia.cloudPath))
                }
            }
        }
    }

    private suspend fun scanForNewCallLogs() = withContext(Dispatchers.IO) {
        val currentCallLogs = CallLogScanner.getCallLogs(applicationContext)
        currentCallLogs.forEach { callRecord ->
            val contentHash = generateChecksum(callRecord.number + callRecord.date + callRecord.duration)
            val existingNonMedia = backupFileDao.getNonMediaByIdAndType(callRecord.id, "CALL_LOG")

            if (existingNonMedia == null || existingNonMedia.contentHash != contentHash) {
                val nonMediaData = NonMediaData(
                    id = callRecord.id,
                    type = "CALL_LOG",
                    contentHash = contentHash,
                    lastModified = callRecord.date,
                    uploadStatus = "PENDING"
                )
                if (existingNonMedia == null) {
                    backupFileDao.insertNonMedia(nonMediaData)
                } else {
                    backupFileDao.updateNonMedia(nonMediaData.copy(cloudPath = existingNonMedia.cloudPath))
                }
            }
        }
    }

    private fun generateChecksum(input: String): String {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val hash = digest.digest(input.toByteArray())
            hash.fold("") { str, it -> str + "%02x".format(it) }
        } catch (e: Exception) {
            Log.e(TAG, "Error generating checksum", e)
            input.hashCode().toString() // Fallback to simpler hash
        }
    }
}