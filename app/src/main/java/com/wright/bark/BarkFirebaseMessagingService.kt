package com.wright.bark

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class BarkFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        HistoryStore.prefs(this).edit().putString("fcm_token", token).remove("token_error").apply()
    }

    override fun onMessageReceived(msg: RemoteMessage) {
        val d = msg.data
        val title = d["title"] ?: msg.notification?.title ?: "Bark"
        val subtitle = d["subtitle"] ?: ""
        val body = d["body"] ?: msg.notification?.body ?: ""
        val url = d["url"] ?: ""
        val group = d["group"] ?: ""
        val icon = d["icon"] ?: ""
        HistoryStore.add(this, title, subtitle, body, url, group, icon)
        ensureChannel()
        val intent = if (url.isNotBlank()) Intent(Intent.ACTION_VIEW, Uri.parse(url))
            else Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(this, (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = listOf(subtitle, body).filter { it.isNotBlank() }.joinToString("\n")
        val n = NotificationCompat.Builder(this, "bark_default")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .apply { if (group.isNotBlank()) setGroup(group) }
            .build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel("bark_default") == null) {
                nm.createNotificationChannel(
                    NotificationChannel("bark_default", "Bark 推送", NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }
    }
}
