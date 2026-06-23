package com.example.advancedbackgroundrecorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private val REQUIRED_PERMISSIONS = mutableListOf(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO
    ).apply {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }.toTypedArray()

    private val BACKUP_PERMISSIONS = mutableListOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.READ_SMS,
        Manifest.permission.READ_CALENDAR
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.READ_MEDIA_IMAGES)
            add(Manifest.permission.READ_MEDIA_VIDEO)
            add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }.toTypedArray()

    private val ALL_PERMISSIONS = REQUIRED_PERMISSIONS + BACKUP_PERMISSIONS

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.entries.all { it.value }
        if (granted) {
            Toast.makeText(this, "All permissions granted", Toast.LENGTH_SHORT).show()
            enqueuePeriodicBackupWorker()
        } else {
            Toast.makeText(this, "Permissions not granted by the user.", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val startRecordingButton: Button = findViewById(R.id.start_recording_button)
        val stopRecordingButton: Button = findViewById(R.id.stop_recording_button)
        val settingsButton: Button = findViewById(R.id.settings_button)

        startRecordingButton.setOnClickListener {
            if (allPermissionsGranted()) {
                startRecordingService()
            } else {
                requestPermissions()
            }
        }

        stopRecordingButton.setOnClickListener {
            stopRecordingService()
        }

        settingsButton.setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java)
            startActivity(intent)
        }

        if (!allPermissionsGranted()) {
            requestPermissions()
        } else {
            enqueuePeriodicBackupWorker()
        }
    }

    private fun allPermissionsGranted() = ALL_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermissions() {
        requestPermissionsLauncher.launch(ALL_PERMISSIONS)
    }

    private fun startRecordingService() {
        val serviceIntent = Intent(this, CameraRecordingService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, serviceIntent)
        } else {
            startService(serviceIntent)
        }
        Toast.makeText(this, "Recording started", Toast.LENGTH_SHORT).show()
    }

    private fun stopRecordingService() {
        val serviceIntent = Intent(this, CameraRecordingService::class.java)
        stopService(serviceIntent)
        Toast.makeText(this, "Recording stopped", Toast.LENGTH_SHORT).show()
    }

    private fun enqueuePeriodicBackupWorker() {
        val backupWorkRequest = PeriodicWorkRequestBuilder<BackupWorker>(
            15, TimeUnit.MINUTES) // Run every 15 minutes
            .addTag(BackupWorker.TAG)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "BackupWork",
            ExistingPeriodicWorkPolicy.UPDATE,
            backupWorkRequest
        )
        Log.d("MainActivity", "Periodic Backup Worker enqueued.")
    }
