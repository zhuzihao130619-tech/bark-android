package com.wright.bark

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.net.HttpURLConnection
import java.net.URL
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).
//
// Bark push parameters mapped to Android as closely as the platform allows:
// title/subtitle/body/group/url/icon/image/level/copy/autoCopy/badge/sound/
// call/ttl/id/isArchive/ciphertext. Android limits: channel sound/importance
// are locked once a channel exists (so each level/sound gets its own channel),
// critical cannot force volume, badge display depends on the launcher, and
// timeSensitive only bypasses Do Not Disturb after the user grants DND access.

class BarkFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        HistoryStore.prefs(this).edit().putString("fcm_token", token).remove("token_error").apply()
        // iOS re-registers every server when the device token changes; keep keys.
        try { ServerStore.registerAll(this, token) } catch (_: Exception) { }
    }

    override fun onMessageReceived(msg: RemoteMessage) {
        // Bark server lowercases extension parameter names; normalize all keys.
        var d: Map<String, String> = msg.data.mapKeys { it.key.lowercase() }
        // Bark encrypted push: data.ciphertext = base64(AES-CBC(JSON)) when enabled.
        val ciphertext = d["ciphertext"]
        if (!ciphertext.isNullOrBlank()) {
            decrypt(ciphertext, d["iv"])?.let { plain ->
                try {
                    val o = JSONObject(plain)
                    val merged = d.toMutableMap()
                    o.keys().forEach { k -> merged[k.lowercase()] = o.optString(k) }
                    d = merged
                } catch (_: Exception) { /* keep raw payload */ }
            }
        }
        val title = d["title"] ?: msg.notification?.title ?: "Bark"
        val subtitle = d["subtitle"] ?: ""
        val markdown = d["markdown"] ?: ""
        val msgType = when {
            markdown.isNotBlank() -> "markdown"
            (d["type"] ?: "").trim().lowercase() == "markdown" -> "markdown"
            else -> (d["type"] ?: "").trim().lowercase()
        }
        val body = markdown.ifBlank { d["body"] ?: msg.notification?.body ?: "" }
        val url = d["url"] ?: ""
        val group = d["group"] ?: ""
        val icon = d["icon"] ?: ""
        val image = d["image"] ?: ""
        val level = (d["level"] ?: "active").trim().lowercase()
        val copy = d["copy"] ?: ""
        val autoCopy = truthy(d["autocopy"]) || truthy(d["automaticallycopy"])
        val badge = d["badge"]?.trim()?.toIntOrNull()
        val soundUrl = (d["soundurl"] ?: "").trim()
        val sound = (d["sound"] ?: "").trim()
        val call = truthy(d["call"])
        val ttlSeconds = d["ttl"]?.trim()?.toLongOrNull()?.takeIf { it > 0 }
        val pushId = (d["id"] ?: "").trim()
        val prefs = HistoryStore.prefs(this)
        val isArchive = when (d["isarchive"]?.trim()?.lowercase()) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        } ?: prefs.getBoolean("archive_by_default", true)
        // delete=1 (iOS AppDelegate): only with an id; remove that notification +
        // its history entry and show nothing. Without an id iOS ignores it.
        if (truthy(d["delete"])) {
            if (pushId.isNotBlank()) {
                val nmDel = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                nmDel.cancel(pushId, pushId.hashCode().let { if (it == 0) 1 else it })
                HistoryStore.deleteByPushId(this, pushId)
            }
            return
        }
        if (isArchive) HistoryStore.add(this, title, subtitle, body, url, group, icon, ttlSeconds, pushId, msgType, image)
        HistoryStore.pruneExpired(this)

        // autoCopy: Android 10+ may block clipboard writes from the background;
        // best effort only, never crash the push.
        if (autoCopy) {
            try {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Bark", copy.ifBlank { body }))
            } catch (_: Exception) { }
        }

        // soundUrl (iOS SoundUrlProcessor): download the clip and play it ourselves
        // on a silent channel, because a channel sound must be a local resource.
        val soundFile = if (soundUrl.startsWith("http")) downloadSound(soundUrl) else null
        val channelId = if (soundFile != null) ensureSilentHighChannel()
            else ensureChannelFor(level, sound, call)

        // Tapping opens the push URL when present, otherwise the history tab.
        val tapIntent = if (url.isNotBlank()) {
            val target = if (url.contains("://")) url else "https://$url"
            Intent(Intent.ACTION_VIEW, Uri.parse(target))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_HISTORY, true)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
        }
        val notifId = if (pushId.isNotBlank()) {
            pushId.hashCode().let { if (it == 0) 1 else it }
        } else {
            (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        }
        val pi = PendingIntent.getActivity(
            this, notifId, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconBitmap = if (icon.isNotBlank()) downloadBitmap(icon) else null
        val imageBitmap = if (image.isNotBlank()) downloadBitmap(image) else null

        val text = if (subtitle.isNotBlank() && body.isNotBlank()) body
            else listOf(subtitle, body).filter { it.isNotBlank() }.joinToString("\n")
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_bark)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(
                when (level) {
                    "passive" -> NotificationCompat.PRIORITY_LOW
                    "critical" -> NotificationCompat.PRIORITY_MAX
                    else -> NotificationCompat.PRIORITY_HIGH
                }
            )
            .setCategory(
                if (level == "critical" || call) NotificationCompat.CATEGORY_ALARM
                else NotificationCompat.CATEGORY_MESSAGE
            )
        if (subtitle.isNotBlank()) builder.setSubText(subtitle)
        if (group.isNotBlank()) builder.setGroup(group)
        if (badge != null && badge >= 0) builder.setNumber(badge)
        if (level == "passive") builder.setSilent(true)
        if (iconBitmap != null) builder.setLargeIcon(iconBitmap)
        if (imageBitmap != null) {
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(imageBitmap)
                    .setSummaryText(text)
            )
        } else {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))
        }
        if (copy.isNotBlank()) {
            val copyIntent = Intent(this, CopyReceiver::class.java)
                .setAction(CopyReceiver.ACTION_COPY)
                .putExtra(CopyReceiver.EXTRA_TEXT, copy)
            val copyPi = PendingIntent.getBroadcast(
                this, notifId xor 0x5eed, copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(android.R.drawable.ic_menu_edit, "复制", copyPi)
        }
        val n = builder.build()
        // call=1: repeat the ringtone for 30s (iOS CallProcessor), then stop.
        // critical does not loop on iOS, so it is not insistent here either.
        if (call) n.flags = n.flags or Notification.FLAG_INSISTENT
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val tag = pushId.ifBlank { null }
        nm.notify(tag, notifId, n)
        if (call) CallStopReceiver.schedule(this, tag, notifId)
        soundFile?.let { playFile(it) }
        // Group summary so grouped pushes bundle correctly on all OEMs.
        if (group.isNotBlank() && level != "passive") {
            val summary = NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_stat_bark)
                .setContentTitle(group)
                .setContentText(title)
                .setStyle(NotificationCompat.InboxStyle().addLine(title).setSummaryText(group))
                .setGroup(group)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            nm.notify("bark_group_$group", group.hashCode().let { if (it == 0) 2 else it }, summary)
        }
    }

    private fun truthy(v: String?): Boolean =
        v?.trim()?.lowercase() in setOf("1", "true", "yes")

    /** Short-timeout bitmap fetch for icon/image; any failure falls back to no bitmap. */
    private fun downloadBitmap(urlStr: String): Bitmap? {
        if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Bark-Android")
            }
            if (conn.responseCode !in 200..299) null
            else {
                val bytes = conn.inputStream.use { it.readBytes() }
                // Downsample to <= 1080px wide so a huge image cannot OOM the service.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 1080) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Resolve a Bark `sound` value to a local URI.
     * Returns null for silent, and falls back to the default notification
     * sound for iOS ringtone names / http(s) URLs Android cannot use directly.
     */
    private fun resolveSound(sound: String): Uri? {
        val s = sound.trim()
        return when {
            s.isEmpty() || s.equals("default", true) ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            s.equals("silent", true) || s.equals("none", true) -> null
            s.equals("alarm", true) ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            s.equals("ringtone", true) || s.equals("call", true) ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            s.startsWith("content://") || s.startsWith("android.resource://") ||
                s.startsWith("file://") -> Uri.parse(s)
            s.startsWith("http://") || s.startsWith("https://") ->
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            else -> findSystemRingtone(s)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    private fun findSystemRingtone(name: String): Uri? {
        return try {
            val rm = RingtoneManager(this).apply { setType(RingtoneManager.TYPE_NOTIFICATION) }
            val cursor = rm.cursor
            var found: Uri? = null
            var partial: Uri? = null
            val n = name.substringBeforeLast(".caf")
            while (cursor.moveToNext()) {
                val title = cursor.getString(RingtoneManager.TITLE_COLUMN_INDEX) ?: continue
                if (title.equals(n, true)) { found = rm.getRingtoneUri(cursor.position); break }
                if (partial == null && title.contains(n, true)) partial = rm.getRingtoneUri(cursor.position)
            }
            if (found == null) found = partial
            cursor.close()
            found
        } catch (_: Exception) {
            null
        }
    }

    /**
     * One channel per level (and per explicit sound, since channel sound is
     * immutable after creation). Returns the channel id to post on.
     */
    private fun ensureChannelFor(level: String, sound: String, call: Boolean): String {
        if (Build.VERSION.SDK_INT < 26) return "bark_default"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val prefs = HistoryStore.prefs(this)
        val ringtoneSilent = prefs.getString("ringtone_mode", "default") == "silent"

        val (channelId, channelName, importance, soundUri, bypassDnd, vibrate) = when {
            level == "passive" -> ChannelSpec(
                "bark_passive", "Bark 静默推送",
                NotificationManager.IMPORTANCE_LOW, null, false, false
            )
            level == "critical" || call -> {
                val uri = if (sound.isNotBlank()) resolveSound(sound)
                    else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ChannelSpec(
                    "bark_critical_" + (uri?.toString()?.hashCode() ?: 0),
                    "Bark 重要告警", NotificationManager.IMPORTANCE_HIGH, uri, true, true
                )
            }
            level == "timesensitive" -> {
                val uri = when {
                    sound.isNotBlank() -> resolveSound(sound)
                    ringtoneSilent -> null
                    else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
                ChannelSpec(
                    "bark_time_sensitive_" + (uri?.toString()?.hashCode() ?: 0),
                    "Bark 时效性推送", NotificationManager.IMPORTANCE_HIGH, uri, true, true
                )
            }
            sound.isNotBlank() -> {
                val uri = resolveSound(sound)
                ChannelSpec(
                    "bark_sound_" + (uri?.toString()?.hashCode() ?: 0),
                    "Bark 自定义铃声推送", NotificationManager.IMPORTANCE_HIGH, uri, false, true
                )
            }
            else -> {
                // active (and no level) -> IMPORTANCE_HIGH so normal pushes peek
                // as heads-up banners, matching pre-1.3.0 bark_default behavior.
                // Sound follows ringtone pref.
                val uri = when (prefs.getString("ringtone_mode", "default")) {
                    "silent" -> null
                    "file" -> prefs.getString("ringtone_uri", "")?.takeIf { it.isNotBlank() }
                        ?.let { Uri.parse(it) }
                    else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
                ChannelSpec(
                    "bark_active_" + (uri?.toString()?.hashCode() ?: 0),
                    "Bark 推送", NotificationManager.IMPORTANCE_HIGH, uri, false, true
                )
            }
        }

        if (nm.getNotificationChannel(channelId) == null) {
            val ch = NotificationChannel(channelId, channelName, importance)
            ch.enableVibration(vibrate)
            if (bypassDnd) {
                // Only truly bypasses DND after the user grants DND access.
                try { ch.setBypassDnd(true) } catch (_: Exception) { }
            }
            val usage = if (level == "critical" || call) AudioAttributes.USAGE_ALARM
                else AudioAttributes.USAGE_NOTIFICATION
            val attrs = AudioAttributes.Builder()
                .setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            ch.setSound(soundUri, attrs)
            nm.createNotificationChannel(ch)
        }
        return channelId
    }

    private data class ChannelSpec(
        val id: String, val name: String, val importance: Int,
        val soundUri: Uri?, val bypassDnd: Boolean, val vibrate: Boolean
    )

    /** Download a soundUrl clip into cache (<= 2 MB, 5s timeout). */
    private fun downloadSound(urlStr: String): java.io.File? {
        var conn: HttpURLConnection? = null
        return try {
            val dir = java.io.File(cacheDir, "sounds").apply { mkdirs() }
            val ext = urlStr.substringAfterLast('.', "mp3").substringBefore('?').take(5)
            val f = java.io.File(dir, "${urlStr.hashCode()}.$ext")
            if (f.exists() && f.length() > 0) return f
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000; readTimeout = 5000; instanceFollowRedirects = true
            }
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return null
            f.writeBytes(bytes); f
        } catch (_: Exception) { null } finally { conn?.disconnect() }
    }

    private fun playFile(f: java.io.File) {
        try {
            android.media.MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                )
                setDataSource(f.absolutePath)
                setOnCompletionListener { it.release() }
                prepare(); start()
            }
        } catch (_: Exception) { }
    }

    private fun ensureSilentHighChannel(): String {
        val id = "bark_sound_url"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(id) == null) {
            val ch = NotificationChannel(id, "Bark 自定义音频推送", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(null, null)
            ch.enableVibration(true)
            nm.createNotificationChannel(ch)
        }
        return id
    }

    /**
     * Port of iOS Model/Algorithm.swift AESCryptoModel: AES128/192/256 ×
     * CBC/ECB/GCM, pkcs7/noPadding; CBC iv 16, GCM iv 12 (tag appended,
     * CryptoSwift .combined), ECB no iv. A push-provided iv wins.
     */
    private fun decrypt(ciphertextB64: String, pushIv: String?): String? {
        val prefs = HistoryStore.prefs(this)
        if (!prefs.getBoolean("enc_enabled", false)) return null
        val algorithm = prefs.getString("enc_algorithm", "") ?: ""
        val key = prefs.getString("enc_key", "") ?: ""
        if (algorithm.isNotEmpty() && key.length != encKeyLength(algorithm)) return null
        if (key.length !in listOf(16, 24, 32)) return null
        val mode = (prefs.getString("enc_mode", "CBC") ?: "CBC").uppercase()
        val padding = if (prefs.getString("enc_padding", "pkcs7") == "noPadding") "NoPadding" else "PKCS5Padding"
        val iv = pushIv?.takeIf { it.isNotBlank() } ?: prefs.getString("enc_iv", "") ?: ""
        val keySpec = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES")
        return try {
            val cipher = when (mode) {
                "ECB" -> Cipher.getInstance("AES/ECB/$padding").apply { init(Cipher.DECRYPT_MODE, keySpec) }
                "GCM" -> {
                    if (iv.length != 12) return null
                    Cipher.getInstance("AES/GCM/NoPadding").apply {
                        init(Cipher.DECRYPT_MODE, keySpec,
                            javax.crypto.spec.GCMParameterSpec(128, iv.toByteArray(Charsets.UTF_8)))
                    }
                }
                else -> {
                    if (iv.length != 16) return null
                    Cipher.getInstance("AES/CBC/$padding").apply {
                        init(Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(iv.toByteArray(Charsets.UTF_8)))
                    }
                }
            }
            String(cipher.doFinal(Base64.decode(ciphertextB64, Base64.DEFAULT)), Charsets.UTF_8)
                .trimEnd('\u0000')
        } catch (_: Exception) { null }
    }
}
