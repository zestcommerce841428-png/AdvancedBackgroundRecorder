package com.example.advancedbackgroundrecorder

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import android.util.Log

class ScheduleRecordingWorker(appContext: Context, workerParams: WorkerParameters): Worker(appContext, workerParams) {

    companion object {
        const val TAG = "ScheduleRecordingWorker"
        const val KEY_RECORDING_DURATION = "recording_duration"
    }

    override fun doWork(): Result {
        Log.d(TAG, "Scheduled recording worker started")

        val recordingDuration = inputData.getLong(KEY_RECORDING_DURATION, 0L)

        val serviceIntent = Intent(applicationContext, CameraRecordingService::class.java)
        serviceIntent.action = "START_RECORDING"

        // Start the foreground service
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(applicationContext, serviceIntent)
        } else {
            applicationContext.startService(serviceIntent)
        }

        // The service itself handles stopping after max_duration if configured
        // Here, we just ensure the service is started.

        Log.d(TAG, "Scheduled recording worker finished. Service started.")
        return Result.success()
    }
}