
package br.edu.utfpr.roadifylogger.data.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import br.edu.utfpr.roadifylogger.MainActivity
import br.edu.utfpr.roadifylogger.R

class RecordingService : Service() {

    companion object {
        const val CHANNEL_ID = "RoadifyRecordingChannel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"
        const val EXTRA_LOCATION_ACTIVE = "EXTRA_LOCATION_ACTIVE"
        const val EXTRA_MICROPHONE_ACTIVE = "EXTRA_MICROPHONE_ACTIVE"
        const val EXTRA_CAMERA_ACTIVE = "EXTRA_CAMERA_ACTIVE"
        const val EXTRA_RECORDING_ACTIVE = "EXTRA_RECORDING_ACTIVE"
    }

    private var recordingActive = true
    private var recordingWakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        val action = intent?.action

        when (action) {
            ACTION_START -> {
                startRecordingForeground(intent)
            }

            ACTION_STOP -> {
                releaseRecordingWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            else -> {
                // Fallback caso o serviço seja reiniciado.
                startRecordingForeground(intent)
            }
        }

        return START_NOT_STICKY
    }

    private fun startRecordingForeground(intent: Intent?) {
        recordingActive = intent?.getBooleanExtra(EXTRA_RECORDING_ACTIVE, true) ?: true
        updateRecordingWakeLock(recordingActive)
        val locationActive = intent?.getBooleanExtra(EXTRA_LOCATION_ACTIVE, false) == true
        val microphoneActive = intent?.getBooleanExtra(EXTRA_MICROPHONE_ACTIVE, false) == true
        val cameraActive = intent?.getBooleanExtra(EXTRA_CAMERA_ACTIVE, false) == true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var foregroundTypes = 0
            if (locationActive) foregroundTypes = foregroundTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            if (microphoneActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                foregroundTypes = foregroundTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (cameraActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                foregroundTypes = foregroundTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            if (foregroundTypes == 0) {
                if ((microphoneActive || cameraActive) && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(), 0)
                    return
                }
                stopSelf()
                return
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(), foregroundTypes)
        } else {
            startForeground(NOTIFICATION_ID, createNotification())
        }
    }

    private fun updateRecordingWakeLock(shouldHold: Boolean) {
        if (shouldHold) {
            if (recordingWakeLock?.isHeld == true) return
            val powerManager = getSystemService(PowerManager::class.java) ?: return
            recordingWakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$packageName:RoadMeasurement",
            ).apply {
                setReferenceCounted(false)
                acquire()
            }
        } else {
            releaseRecordingWakeLock()
        }
    }

    private fun releaseRecordingWakeLock() {
        recordingWakeLock?.let { wakeLock ->
            if (wakeLock.isHeld) wakeLock.release()
        }
        recordingWakeLock = null
    }

    override fun onDestroy() {
        releaseRecordingWakeLock()
        super.onDestroy()
    }

    private fun createNotification(): Notification {
        val notificationIntent =
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or
                    PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(
                getString(
                    if (recordingActive) R.string.recording_notification_text
                    else R.string.voice_notification_waiting,
                )
            )
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recording_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(
                    R.string.recording_notification_description
                )
            }

            val manager =
                getSystemService(NotificationManager::class.java)

            manager?.createNotificationChannel(channel)
        }
    }
}
