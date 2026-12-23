package com.wright.bark;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import java.util.Map;

public class BarkMessagingService extends FirebaseMessagingService {
    public static final String CHANNEL = "bark_default";

    public static void ensureChannel(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Bark 推送", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Bark 推送通知");
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
    }

    public static void showNotification(Context c, String title, String body, String url, String group) {
        ensureChannel(c);
        Intent intent;
        if (url != null && !url.isEmpty()) {
            intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        } else {
            intent = new Intent(c, MainActivity.class);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, (int) System.currentTimeMillis(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title == null || title.isEmpty() ? "Bark" : title)
                .setContentText(body == null ? "" : body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body == null ? "" : body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi);
        if (group != null && !group.isEmpty()) b.setGroup(group);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), b.build());
    }

    @Override
    public void onMessageReceived(RemoteMessage msg) {
        Map<String, String> d = msg.getData();
        String title = d.get("title");
        String body = d.get("body");
        if (body == null) body = d.get("message");
        if (msg.getNotification() != null) {
            if (title == null) title = msg.getNotification().getTitle();
            if (body == null) body = msg.getNotification().getBody();
        }
        String url = d.get("url");
        String group = d.get("group");
        String icon = d.get("icon");
        HistoryStore.add(this, title, body, url, group, icon);
        showNotification(this, title, body, url, group);
    }

    @Override
    public void onNewToken(String token) {
        HistoryStore.prefs(this).edit().putString("token", token).apply();
    }
}
