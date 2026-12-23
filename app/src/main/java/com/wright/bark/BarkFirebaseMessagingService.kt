package com.wright.bark

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).

class BarkFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        HistoryStore.prefs(this).edit().putString("fcm_token", token).remove("token_error").apply()
    }

    override fun onMessageReceived(msg: RemoteMessage) {
        var d: Map<String, String> = msg.data
        // Bark encrypted push: data.ciphertext = base64(AES-CBC(JSON)) when enabled.
        val ciphertext = d["ciphertext"]
        if (!ciphertext.isNullOrBlank()) {
            decrypt(ciphertext)?.let { plain ->
                try {
                    val o = JSONObject(plain)
                    val merged = d.toMutableMap()
                    o.keys().forEach { k -> merged[k] = o.optString(k) }
                    d = merged
                } catch (_: Exception) { /* keep raw payload */ }
            }
        }
        val title = d["title"] ?: msg.notification?.title ?: "Bark"
        val subtitle = d["subtitle"] ?: ""
        val body = d["body"] ?: msg.notification?.body ?: ""
        val url = d["url"] ?: ""
        val group = d["group"] ?: ""
        val icon = d["icon"] ?: ""
        val prefs = HistoryStore.prefs(this)
        val isArchive = when (d["isArchive"]?.trim()?.lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        } ?: prefs.getBoolean("archive_by_default", true)
        if (isArchive) HistoryStore.add(this, title, subtitle, body, url, group, icon)
        ensureChannel()
        // Tapping the notification opens the app on the history tab.
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_HISTORY, true)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        val pi = PendingIntent.getActivity(
            this, (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = listOf(subtitle, body).filter { it.isNotBlank() }.joinToString("\n")
        val n = NotificationCompat.Builder(this, "bark_default")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .apply {
                if (group.isNotBlank()) setGroup(group)
                when (prefs.getString("ringtone_mode", "default")) {
                    "silent" -> setSilent(true)
                    "file" -> prefs.getString("ringtone_uri", "")?.takeIf { it.isNotBlank() }
                        ?.let { setSound(Uri.parse(it)) }
                    "system" -> setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    )
                }
            }
            .build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }

    private fun decrypt(ciphertextB64: String): String? {
        val prefs = HistoryStore.prefs(this)
        if (!prefs.getBoolean("enc_enabled", false)) return null
        val key = prefs.getString("enc_key", "") ?: ""
        if (key.length !in listOf(16, 24, 32)) return null
        val iv = (prefs.getString("enc_iv", "") ?: "").ifBlank { key.take(16) }
        if (iv.length != 16) return null
        return try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
                IvParameterSpec(iv.toByteArray(Charsets.UTF_8))
            )
            String(cipher.doFinal(Base64.decode(ciphertextB64, Base64.DEFAULT)), Charsets.UTF_8)
        } catch (_: Exception) { null }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel("bark_default") != null) return
        val prefs = HistoryStore.prefs(this)
        val ch = NotificationChannel(
            "bark_default", "Bark 推送", NotificationManager.IMPORTANCE_HIGH
        )
        ch.enableVibration(true)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        when (prefs.getString("ringtone_mode", "default")) {
            "silent" -> ch.setSound(null, null)
            "file" -> prefs.getString("ringtone_uri", "")?.takeIf { it.isNotBlank() }
                ?.let { ch.setSound(Uri.parse(it), attrs) }
            "system" -> ch.setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), attrs
            )
        }
        nm.createNotificationChannel(ch)
    }
}
