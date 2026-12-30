package io.github.igonro.troulagames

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

private const val CHANNEL = "room"
private const val NOTIFICATION_ID = 1

/**
 * Mantiene viva la aplicación mientras la sala de este móvil está abierta. Sin esto, Android la congela a los pocos segundos de
 * salir a otra, por ejemplo para enviar la invitación, y se corta la conexión con todos.
 */
class RoomService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = NotificationChannel(CHANNEL, getString(R.string.room_notification_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_connect)
            .setContentTitle(getString(R.string.room_notification))
            .setContentText(getString(R.string.room_notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: IllegalStateException) {
            // Justo se ha salido de la aplicación.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        fun start(context: Context) {
            try {
                context.startService(Intent(context, RoomService::class.java))
            } catch (_: IllegalStateException) {
                // Justo se ha salido de la aplicación. La sala funciona, pero solo mientras esté en pantalla.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RoomService::class.java))
        }
    }
}
