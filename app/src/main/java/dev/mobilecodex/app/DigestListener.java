package dev.mobilecodex.app;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class DigestListener extends NotificationListenerService {
    @Override public void onListenerConnected() {
        for (int id : DigestWidget.ids(this)) DigestWidget.draw(this, id);
        StatusBarNotification[] active = getActiveNotifications();
        if (active != null) for (StatusBarNotification item : active) onNotificationPosted(item);
    }

    @Override public void onNotificationPosted(StatusBarNotification item) {
        if (!"com.openai.chatgpt".equals(item.getPackageName())) return;
        Notification n = item.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Bundle b = n.extras;
        if (b == null) return;
        String title = b.getCharSequence(Notification.EXTRA_TITLE, "").toString();
        String text = b.getCharSequence(Notification.EXTRA_BIG_TEXT, "").toString().trim();
        if (text.isEmpty()) text = b.getCharSequence(Notification.EXTRA_TEXT, "").toString();
        String combined = title + " " + text;
        for (int id : DigestWidget.ids(this)) {
            SharedPreferences s = DigestWidget.prefs(this, id);
            String key = s.getString("key", "");
            if (key.isEmpty() || !combined.contains(key) || item.getPostTime() <= s.getLong("time", 0)) continue;
            String preview = text.trim().isEmpty() ? title : text;
            s.edit().putString("body", preview.substring(0, Math.min(500, preview.length())))
                .putLong("time", item.getPostTime()).apply();
            DigestWidget.draw(this, id);
        }
    }
}
