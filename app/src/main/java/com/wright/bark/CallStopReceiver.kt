package com.wright.bark

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

// MIT License — Copyright (c) 2018 Feng (Finb/Bark).
// Bark `call=1` (iOS CallProcessor): ring repeatedly for 30 seconds, then stop.
// The notification is posted with FLAG_INSISTENT; after 30s this receiver
// re-posts the same notification without the flag and with onlyAlertOnce,
// which silences it while keeping it in the shade.

class CallStopReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tag = intent.getStringExtra(EXTRA_TAG)
        val id = intent.getIntExtra(EXTRA_ID, 0)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val active = nm.activeNotifications.firstOrNull { it.id == id && it.tag == tag } ?: return
        val n = active.notification
        if (n.flags and Notification.FLAG_INSISTENT == 0) return
        val quiet = Notification.Builder.recoverBuilder(context, n).setOnlyAlertOnce(true).build()
        quiet.flags = quiet.flags and Notification.FLAG_INSISTENT.inv()
        nm.notify(tag, id, quiet)
    }

    companion object {
        private const val EXTRA_TAG = "tag"
        private const val EXTRA_ID = "id"
        const val CALL_SECONDS = 30L

        fun schedule(c: Context, tag: String?, id: Int) {
            val i = Intent(c, CallStopReceiver::class.java)
                .putExtra(EXTRA_TAG, tag).putExtra(EXTRA_ID, id)
            val pi = PendingIntent.getBroadcast(
                c, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = c.getSystemService(AlarmManager::class.java) ?: return
            val at = SystemClock.elapsedRealtime() + CALL_SECONDS * 1000
            try {
                if (android.os.Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
                else am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            } catch (_: SecurityException) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
            }
        }
    }
}
