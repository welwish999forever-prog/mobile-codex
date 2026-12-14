package dev.mobilecodex.app;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class DigestListener extends NotificationListenerService {
    private static volatile DigestListener current;

    static boolean connected() { return current != null; }

    static void refresh(android.content.Context c) {
        DigestListener service = current;
        try {
            if (service == null) {
                android.content.ComponentName component = new android.content.ComponentName(c, DigestListener.class);
                if (c.getSystemService(android.app.NotificationManager.class).isNotificationListenerAccessGranted(component))
                    requestRebind(component);
                return;
            }
            StatusBarNotification[] active = service.getActiveNotifications();
            if (active != null) for (StatusBarNotification item : active)
                if (item != null && android.text.format.DateUtils.isToday(item.getPostTime()))
                    service.onNotificationPosted(item);
        } catch (SecurityException | IllegalStateException ignored) {
            // Permission or binding can change during a refresh.
        }
    }

    @Override public void onListenerDisconnected() {
        current = null;
        for (int id : DigestWidget.ids(this)) DigestWidget.draw(this, id);
    }

    @Override public void onListenerConnected() {
        current = this;
        refresh(this);
        for (int id : DigestWidget.ids(this)) DigestWidget.draw(this, id);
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
        if (text.isEmpty()) {
            CharSequence[] lines = b.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null) text = android.text.TextUtils.join("\n", lines);
        }
        if (text.isEmpty()) text = b.getCharSequence(Notification.EXTRA_SUB_TEXT, "").toString();
        long now = System.currentTimeMillis();
        for (int id : DigestWidget.ids(this)) {
            SharedPreferences s = DigestWidget.prefs(this, id);
            String key = s.getString("key", "");
            boolean migrated = s.getBoolean("custom",false) && DigestFilter.daily(key);
            if (migrated && s.getBoolean("manual",false)) continue;
            if ((!migrated && s.getBoolean("custom",false)) || key.isEmpty() || !android.text.format.DateUtils.isToday(item.getPostTime())) continue;
            DigestWidget.clearInvalidDigest(s);
            if (s.getBoolean("page",false) && DigestFilter.current(s.getLong("time",0),now)) continue;
            String preview = DigestFilter.match(key, title, text, now);
            if (preview == null && DigestFilter.daily(key)) {
                preview = DigestFilter.match(key, title, b.getCharSequence(Notification.EXTRA_TEXT, "").toString(), now);
                CharSequence[] lines = b.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
                if (preview == null && lines != null)
                    preview = DigestFilter.match(key, title, android.text.TextUtils.join("\n", lines), now);
            }
            if (preview == null) {
                if (item.getPostTime() > s.getLong("seen", 0)) {
                    s.edit().putLong("seen", item.getPostTime()).apply();
                    DigestWidget.draw(this, id);
                }
                continue;
            }
            if (item.getPostTime() < s.getLong("time", 0)) continue;
            if (migrated) {
                preview = DigestFilter.stripDate(preview);
                if (s.getBoolean("strict",false) && !DigestFields.matchesConfig(preview,
                        s.getString("fields",""),s.getString("limits",""))) continue;
            }
            if (item.getPostTime() == s.getLong("time", 0) && preview.equals(s.getString("body", ""))) continue;
            s.edit().putBoolean("page",false).putBoolean("manual", false).putString("body", preview.substring(0, Math.min(500, preview.length())))
                .putLong("time", item.getPostTime()).apply();
            DigestWidget.draw(this, id);
        }
    }
}
