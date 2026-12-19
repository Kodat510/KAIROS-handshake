package com.kairos.handshake.listen

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.kairos.handshake.HandshakeApp
import com.kairos.handshake.MainActivity
import com.kairos.handshake.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps listening alive, with an ongoing notification (Pause or Resume, Stop).
 * Started only from a tap in the app; the microphone runs only while it is in the foreground.
 */
class ListenService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val pipeline get() = (application as HandshakeApp).container.listen
    private var observing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                pipeline.stop()
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> pipeline.pause()
            else -> {
                if (!goForeground()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                // Subscribe extraction before the first sentence arrives.
                (application as HandshakeApp).container.extraction
                pipeline.start()
            }
        }
        observe()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun goForeground(): Boolean {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(ListenStatus.LOADING), serviceTypes())
        return true
    }

    /** Only the types the running Android version has: microphone from API 30, connectedDevice from API 29. */
    private fun serviceTypes(): Int {
        var types = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        // From API 31 connectedDevice needs a Nearby permission; without it the table link is off anyway.
        val linkAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (linkAllowed) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        return types
    }

    private fun observe() {
        if (observing) return
        observing = true
        scope.launch {
            pipeline.state.distinctUntilChangedBy { it.status }.collect { state ->
                if (state.status == ListenStatus.IDLE) {
                    ServiceCompat.stopForeground(this@ListenService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(state.status))
                }
            }
        }
    }

    private fun notification(status: ListenStatus): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.listen_channel), NotificationManager.IMPORTANCE_LOW),
        )
        val paused = status == ListenStatus.PAUSED
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val toggle = Notification.Action.Builder(
            null,
            getString(if (paused) R.string.listen_resume else R.string.listen_pause),
            servicePending(if (paused) ACTION_START else ACTION_PAUSE, REQUEST_TOGGLE),
        ).build()
        val stop = Notification.Action.Builder(null, getString(R.string.action_stop), servicePending(ACTION_STOP, REQUEST_STOP))
            .build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(if (paused) R.string.listen_paused else R.string.listen_on))
            .setContentText(getString(R.string.listen_notification_body))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(toggle)
            .addAction(stop)
            .build()
    }

    private fun servicePending(action: String, request: Int) = PendingIntent.getService(
        this, request, Intent(this, ListenService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL = "listening"
        private const val NOTIFICATION_ID = 1
        private const val REQUEST_TOGGLE = 1
        private const val REQUEST_STOP = 2
        private const val ACTION_START = "com.kairos.handshake.listen.START"
        private const val ACTION_PAUSE = "com.kairos.handshake.listen.PAUSE"
        private const val ACTION_STOP = "com.kairos.handshake.listen.STOP"

        /** Call from a user tap, with RECORD_AUDIO already granted. */
        fun start(context: Context) {
            context.startForegroundService(Intent(context, ListenService::class.java).setAction(ACTION_START))
        }

        fun pause(context: Context) {
            context.startService(Intent(context, ListenService::class.java).setAction(ACTION_PAUSE))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, ListenService::class.java).setAction(ACTION_STOP))
        }
    }
}
