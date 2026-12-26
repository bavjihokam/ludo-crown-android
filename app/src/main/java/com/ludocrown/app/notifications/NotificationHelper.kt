package com.ludocrown.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ludocrown.app.R

class NotificationHelper(private val context: Context) {
    private val channelId = "ludo_crown_alerts"

    init {
        createChannel()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                channelId,
                "Ludo Crown Match & Invite Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Room invites, daily bonuses, and tournament updates"
            }
            mgr.createNotificationChannel(channel)
        }
    }

    fun sendNotification(title: String, body: String, id: Int = (System.currentTimeMillis() % 10000).toInt()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notif = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_launcher_crown)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            mgr.notify(id, notif)
        } catch (_: Exception) {
        }
    }
}
