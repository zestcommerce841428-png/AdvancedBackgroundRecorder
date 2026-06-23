package com.example.advancedbackgroundrecorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import androidx.preference.PreferenceManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.camera.video.FileOutputOptions
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CameraRecordingService : LifecycleService() {

    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private lateinit var cameraProviderFuture: ListenableFuture<ProcessCameraProvider>
    private var camera: Camera? = null
    private var isRecording = false
    private var audioManager: AudioManager? = null
    private var originalRingerMode: Int = AudioManager.RINGER_MODE_NORMAL

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "CameraRecordingChannel"
        private const val NOTIFICATION_ID = 123
        private const val TAG = "CameraRecordingService"
    }

    override fun onCreate() {
        super.onCreate()
        cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            "START_RECORDING" -> startRecording()
            "STOP_RECORDING" -> stopRecording()
            else -> startRecording() // Default to start recording
        }
        return START_STICKY
    }

    private fun startRecording() {
        if (isRecording) return

        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this)
        val videoResolution = sharedPreferences.getString("video_resolution", "1080p")
        val videoQuality = sharedPreferences.getString("video_quality", "medium")
        val maxDuration = sharedPreferences.getString("max_duration", "60")?.toLongOrNull() ?: 60L
        val silentRecording = sharedPreferences.getBoolean("silent_recording", false)
        val cameraSelection = sharedPreferences.getString("camera_selection", "back")
        val saveToAppPrivateStorage = sharedPreferences.getBoolean("save_to_app_private_storage", false)

        if (silentRecording) {
            originalRingerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
            audioManager?.ringerMode = AudioManager.RINGER_MODE_SILENT
        }

        createNotificationChannel()
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Background Recorder")
            .setContentText("Recording in progress...")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val recorder = Recorder.Builder()
                .setQualitySelector(getQualitySelector(videoResolution, videoQuality))
                .build()
            videoCapture = VideoCapture.withOutput(recorder)

            val cameraSelector = when (cameraSelection) {
                "front" -> CameraSelector.DEFAULT_FRONT_CAMERA
                else -> CameraSelector.DEFAULT_BACK_CAMERA
            }

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    /* lifecycleOwner = */ this,
                    cameraSelector,
                    videoCapture
                )

                val mediaOutputOptions = if (saveToAppPrivateStorage) {
                    val file = getOutputMediaFilePrivate()
                    if (file == null) {
                        Log.e(TAG, "Failed to create private output file.")
                        Toast.makeText(this, "Error creating output file.", Toast.LENGTH_SHORT).show()
                        stopSelf()
                        return@addListener
                    }
                    FileOutputOptions.Builder(file).build()
                } else {
                    MediaStoreOutputOptions.Builder(
                        contentResolver,
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                        .setContentValues(getOutputContentValues(videoResolution))
                        .build()
                }

                recording = videoCapture!!.output
                    .prepareRecording(this, mediaOutputOptions)
                    .withAudioEnabled()
                    .start(ContextCompat.getMainExecutor(this)) { recordEvent ->
                        when(recordEvent) {
                            is VideoRecordEvent.Start -> {
                                Log.d(TAG, "Recording started via CameraX")
                                isRecording = true
                                Toast.makeText(this, "Recording started", Toast.LENGTH_SHORT).show()
                                // Schedule auto-stop if max duration is set
                                if (maxDuration > 0) {
                                    Handler(Looper.getMainLooper()).postDelayed({ stopRecording() }, maxDuration * 1000L)
                                }
                            }
                            is VideoRecordEvent.Finalize -> {
                                if (!recordEvent.hasError()) {
                                    Log.d(TAG, "Recording finalized successfully: ${recordEvent.outputResults.outputUri}")
                                } else {
                                    recording?.close()
                                    recording = null
                                    Log.e(TAG, "Recording failed: ${recordEvent.error}")
                                    Toast.makeText(this, "Recording failed.", Toast.LENGTH_SHORT).show()
                                }
                                stopRecording()
                            }
                        }
                    }

            } catch (exc: Exception) {
                Log.e(TAG, "Use case binding failed", exc)
                Toast.makeText(this, "Error starting recording", Toast.LENGTH_SHORT).show()
                stopSelf()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun stopRecording() {
        if (!isRecording) return

        recording?.stop()
        recording = null
        isRecording = false
        stopForeground(true)
        stopSelf()
        Log.d(TAG, "Recording stopped")
        Toast.makeText(this, "Recording stopped", Toast.LENGTH_SHORT).show()

        // Unbind CameraX use cases
        val cameraProvider = cameraProviderFuture.get()
        cameraProvider.unbindAll()

        // Restore original ringer mode if silent recording was enabled
        if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            audioManager?.ringerMode = originalRingerMode
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopRecording()
        Log.d(TAG, "Service destroyed")
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent) // Call super for LifecycleService
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Camera Recording Channel",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun getQualitySelector(resolution: String?, quality: String?): QualitySelector {
        val videoQuality = when (quality) {
            "high" -> Quality.HIGHEST
            "medium" -> Quality.HD
            "low" -> Quality.SD
            else -> Quality.HIGHEST
        }
        val videoResolution = when (resolution) {
            "1080p" -> Quality.HIGHEST // HIGHEST maps to 1080p usually for back camera
            "720p" -> Quality.HD
            "480p" -> Quality.SD
            else -> Quality.HIGHEST
        }
        return QualitySelector.from(videoQuality, videoResolution)
    }

    private fun getOutputContentValues(resolution: String?): ContentValues {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "VID_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date()))
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/AdvancedBackgroundRecorder")
            }
        }
        return contentValues
    }

    private fun getOutputMediaFilePrivate(): File? {
        val mediaStorageDir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "AdvancedBackgroundRecorder")

        if (!mediaStorageDir.exists()) {
            if (!mediaStorageDir.mkdirs()) {
                Log.e(TAG, "Failed to create private directory")
                return null
            }
        }
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return File(mediaStorageDir.path + File.separator + "VID_" + timeStamp + ".mp4")
    }
