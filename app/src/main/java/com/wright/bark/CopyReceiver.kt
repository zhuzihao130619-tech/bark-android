package com.wright.bark

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

/** Handles the notification「复制」action (Bark `copy` parameter). */
class CopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_COPY) return
        val text = intent.getStringExtra(EXTRA_TEXT) ?: return
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Bark", text))
            Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) { }
    }

    companion object {
        const val ACTION_COPY = "com.wright.bark.ACTION_COPY"
        const val EXTRA_TEXT = "copy_text"
    }
}
