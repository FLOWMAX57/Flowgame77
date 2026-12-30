package com.flowmax.flowdive.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.flowmax.flowdive.FlowApp
import com.flowmax.flowdive.R

fun notification(context: Context, title: String, stop: Intent): Notification {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel("flow", "FLOWDIVE", NotificationManager.IMPORTANCE_LOW))
    val action = PendingIntent.getService(context, title.hashCode(), stop, PendingIntent.FLAG_IMMUTABLE)
    return Notification.Builder(context, "flow")
        .setSmallIcon(R.drawable.ic_flow)
        .setContentTitle(title)
        .setOngoing(true)
        .addAction(Notification.Action.Builder(null, "إيقاف / Stop", action).build())
        .build()
}

/** Keeps the conversation alive, visibly, while another app is in front. */
class VoiceService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val session = (application as FlowApp).session
        if (intent?.action == STOP || intent == null) {
            session.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val stop = Intent(this, VoiceService::class.java).setAction(STOP)
        ServiceCompat.startForeground(
            this, 1, notification(this, "FLOWDIVE يستمع", stop),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        session.start()
        return START_NOT_STICKY
    }

    companion object {
        private const val STOP = "stop"

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, VoiceService::class.java))

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceService::class.java))
        }
    }
}
