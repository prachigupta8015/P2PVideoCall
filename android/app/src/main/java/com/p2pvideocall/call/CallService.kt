package com.p2pvideocall.call

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.p2pvideocall.MainActivity

/**
 * Foreground service (type camera|microphone) that runs ONLY while a call exists.
 * Keeps mic access + the process alive in background and shows the mandatory notification.
 */
class CallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val peer = intent?.getStringExtra(EXTRA_PEER) ?: "peer"
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(peer), type)
        } catch (e: Exception) {
            Log.w(TAG, "startForeground failed", e)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** User swiped the app away from Recents: end the call instead of leaving a headless call running. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        onTaskRemovedHook?.invoke()
        stopSelf()
    }

    private fun buildNotification(peer: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Ongoing call", NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("Video call in progress")
            .setContentText("Connected with $peer. Tap to return.")
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "CallService"
        private const val CHANNEL_ID = "p2p_call"
        private const val NOTIFICATION_ID = 4201
        private const val EXTRA_PEER = "peer"

        @Volatile
        var onTaskRemovedHook: (() -> Unit)? = null

        /** Must be called while the app is in the foreground (Android 12+/14+ FGS rules). */
        fun start(context: Context, peer: String?): Boolean =
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, CallService::class.java).putExtra(EXTRA_PEER, peer),
                )
                true
            } catch (e: Exception) {
                Log.w(TAG, "Could not start call service", e)
                false
            }

        fun stop(context: Context) {
            context.stopService(Intent(context, CallService::class.java))
        }
    }
}