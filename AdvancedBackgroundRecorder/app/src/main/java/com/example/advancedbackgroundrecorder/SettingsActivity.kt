import android.app.TimePickerDialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.concurrent.TimeUnit

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings, SettingsFragment())
                .commit()
        }
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
    }

    class SettingsFragment : PreferenceFragmentCompat(), SharedPreferences.OnSharedPreferenceChangeListener {
        private lateinit var workManager: WorkManager

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.root_preferences, rootKey)
            workManager = WorkManager.getInstance(requireContext())

            findPreference<Preference>("scheduled_start_time")?.setOnPreferenceClickListener { preference ->
                val calendar = Calendar.getInstance()
                val hour = calendar.get(Calendar.HOUR_OF_DAY)
                val minute = calendar.get(Calendar.MINUTE)

                TimePickerDialog(requireContext(), { _, selectedHour, selectedMinute ->
                    preference.sharedPreferences?.edit()
                        ?.putString("scheduled_start_time", String.format("%02d:%02d", selectedHour, selectedMinute))
                        ?.apply()
                    updateScheduledStartTimeSummary(selectedHour, selectedMinute)
                    scheduleRecordingIfEnabled()
                }, hour, minute, true).show()
                true
            }
        }

        override fun onResume() {
            super.onResume()
            preferenceScreen.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
            updateScheduledStartTimeSummaryFromPrefs()
        }

        override fun onPause() {
            super.onPause()
            preferenceScreen.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
        }

        override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
            when (key) {
                "enable_scheduled_recording", "scheduled_start_time", "scheduled_duration" -> {
                    scheduleRecordingIfEnabled()
                }
            }

            // Update summaries for other preferences if needed
            val preference = findPreference<Preference>(key)
            if (preference is EditTextPreference && key == "scheduled_duration") {
                preference.summary = sharedPreferences?.getString(key, "60") + " seconds"
            }
            if (key == "scheduled_start_time") {
                updateScheduledStartTimeSummaryFromPrefs()
            }
        }

        private fun scheduleRecordingIfEnabled() {
            val sharedPreferences = preferenceScreen.sharedPreferences
            val enableScheduledRecording = sharedPreferences?.getBoolean("enable_scheduled_recording", false) ?: false

            if (enableScheduledRecording) {
                val scheduledStartTime = sharedPreferences?.getString("scheduled_start_time", null)
                val scheduledDuration = sharedPreferences?.getString("scheduled_duration", "60")?.toLongOrNull() ?: 60L

                if (scheduledStartTime != null) {
                    val timeParts = scheduledStartTime.split(":")
                    val hour = timeParts[0].toInt()
                    val minute = timeParts[1].toInt()

                    val calendar = Calendar.getInstance()
                    val nowMillis = calendar.timeInMillis

                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                    calendar.set(Calendar.MINUTE, minute)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.set(Calendar.MILLISECOND, 0)

                    var delay = calendar.timeInMillis - nowMillis
                    if (delay < 0) {
                        // If the scheduled time is in the past, schedule for the next day
                        delay += TimeUnit.DAYS.toMillis(1)
                    }

                    val recordingData = Data.Builder()
                        .putLong(ScheduleRecordingWorker.KEY_RECORDING_DURATION, scheduledDuration)
                        .build()

                    val constraints = Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED) // Or CONSTRAINED if needed
                        .build()

                    val scheduledWorkRequest = PeriodicWorkRequestBuilder<ScheduleRecordingWorker>(
                        1, TimeUnit.DAYS) // Check daily
                        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                        .setInputData(recordingData)
                        .setConstraints(constraints)
                        .addTag(ScheduleRecordingWorker.TAG)
                        .build()

                    workManager.enqueueUniquePeriodicWork(
                        "ScheduledRecordingWork",
                        ExistingPeriodicWorkPolicy.UPDATE,
                        scheduledWorkRequest
                    )
                    // Optionally, also enqueue a one-time work for the current day if not already passed.
                    // This is for immediate effect if the user sets a time for later today.
                    // More complex logic needed here for exact one-time/periodic handling.

                    // For now, let's just make it a simple one-time request if enabled
                    val oneTimeWorkRequest = OneTimeWorkRequestBuilder<ScheduleRecordingWorker>()
                        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                        .setInputData(recordingData)
                        .setConstraints(constraints)
                        .addTag(ScheduleRecordingWorker.TAG)
                        .build()
                    workManager.enqueueUniqueWork(
                        "ScheduledRecordingWork_OneTime",
                        ExistingWorkPolicy.REPLACE,
                        oneTimeWorkRequest
                    )

                    Toast.makeText(requireContext(), "Scheduled recording set for $scheduledStartTime", Toast.LENGTH_SHORT).show()

                } else {
                    Toast.makeText(requireContext(), "Please set a scheduled start time", Toast.LENGTH_SHORT).show()
                    cancelScheduledRecording()
                }
            } else {
                cancelScheduledRecording()
            }
        }

        private fun cancelScheduledRecording() {
            workManager.cancelUniqueWork("ScheduledRecordingWork")
            workManager.cancelUniqueWork("ScheduledRecordingWork_OneTime")
            Toast.makeText(requireContext(), "Scheduled recording cancelled", Toast.LENGTH_SHORT).show()
        }

        private fun updateScheduledStartTimeSummary(hour: Int, minute: Int) {
            findPreference<Preference>("scheduled_start_time")?.summary = String.format("%02d:%02d", hour, minute)
        }

        private fun updateScheduledStartTimeSummaryFromPrefs() {
            val sharedPreferences = preferenceScreen.sharedPreferences
            val scheduledStartTime = sharedPreferences?.getString("scheduled_start_time", null)
            if (scheduledStartTime != null) {
                val timeParts = scheduledStartTime.split(":")
                val hour = timeParts[0].toInt()
                val minute = timeParts[1].toInt()
                updateScheduledStartTimeSummary(hour, minute)
            } else {
                findPreference<Preference>("scheduled_start_time")?.summary = "Not set"
            }
            findPreference<EditTextPreference>("scheduled_duration")?.summary = 
                sharedPreferences?.getString("scheduled_duration", "60") + " seconds"
        }
    }
}