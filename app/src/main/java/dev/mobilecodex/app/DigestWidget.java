package dev.mobilecodex.app;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.*;

public class DigestWidget extends AppWidgetProvider {
    static SharedPreferences prefs(Context c, int id) {
        return c.getSharedPreferences("digest_" + id, Context.MODE_PRIVATE);
    }

    static int[] ids(Context c) {
        return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, DigestWidget.class));
    }

    @Override public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        DigestListener.refresh(c);
        for (int id : ids) { draw(c, id); DigestPageJob.schedule(c,id); }
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager manager, int id, Bundle options) {
        draw(c, id);
    }

    @Override public void onDeleted(Context c, int[] ids) {
        for (int id : ids) prefs(c, id).edit().clear().apply();
    }

    static void clearInvalidDigest(SharedPreferences s) {
        String key = s.getString("key", "");
        if (DigestFilter.daily(key) && !s.getBoolean("manual", false) && s.contains("body")
            && DigestFilter.match(key, "", s.getString("body", ""), System.currentTimeMillis()) == null) {
            s.edit().remove("body").remove("time").apply();
        }
    }

    static void draw(Context c, int id) {
        AppWidgetManager manager = AppWidgetManager.getInstance(c);
        SharedPreferences s = prefs(c, id);
        clearInvalidDigest(s);
        String url = s.getString("url", "");
        long time = s.getLong("time", 0);
        boolean enabled = c.getSystemService(NotificationManager.class)
            .isNotificationListenerAccessGranted(new ComponentName(c, DigestListener.class));
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.digest_card);
        int width = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
        boolean small = width > 0 && width < 200;
        v.setTextViewText(R.id.digest_title, s.getString("key", c.getString(R.string.digest_name)));
        v.setInt(R.id.digest_body, "setMaxLines", small ? 2 : 4);
        boolean zh = "保研".equals(s.getString("key", "")) || "zh".equals(Locale.getDefault().getLanguage());
        boolean pageMode = DigestFilter.daily(s.getString("key","")) && DigestPage.valid(url);
        boolean page = pageMode && s.getBoolean("page",false);
        boolean today = pageMode ? DigestFilter.current(time,System.currentTimeMillis()) : android.text.format.DateUtils.isToday(time);
        boolean manual = s.getBoolean("manual", false);
        boolean seen = android.text.format.DateUtils.isToday(s.getLong("seen", 0));
        String status;
        if (url.isEmpty()) status = c.getString(R.string.digest_start);
        else if (today && (enabled || manual || page)) {
            status = s.getString("body", "");
            if (!manual && DigestFilter.daily(s.getString("key", ""))) status = status.replaceFirst("^保研 [0-9]{2}/[0-9]{2} ", "");
        }
        else if (pageMode) status = s.getBoolean("pageMiss",false) ? "尚未读到今日摘要，点开检查登录或日期" : "点此打开日报并同步今日摘要";
        else if (!enabled) status = zh ? "请在设置中开启通知使用权" : c.getString(R.string.digest_off);
        else if (!DigestListener.connected()) status = zh ? "通知服务未连接，点设置重新连接" : "Listener offline. Open setup to reconnect.";
        else if (seen) status = zh ? "今日未匹配到日报，点卡片查看页面" : "No keyword match. Tap for the report.";
        else status = zh ? "今日未收到摘要，点卡片看日报" : "No digest received today. Tap for the report.";
        v.setTextViewText(R.id.digest_body, status);
        if (zh) v.setTextViewText(R.id.digest_edit, "设置");
        v.setTextViewText(R.id.digest_time, !today || (!enabled && !manual && !page) ? "" :
            (page ? "页面 " : manual ? (zh ? "手动 " : "Manual ") : "") +
            new SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()).format(new Date(time)));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent edit = PendingIntent.getActivity(c, id,
            new Intent(c, DigestSettings.class).putExtra("id", id), flags);
        v.setOnClickPendingIntent(R.id.digest_edit, edit);
        v.setOnClickPendingIntent(R.id.digest_root, url.isEmpty() ? edit : pageMode ?
            PendingIntent.getActivity(c, id, new Intent(c,DigestPage.class).putExtra("id",id), flags) :
            PendingIntent.getActivity(c, id, new Intent(Intent.ACTION_VIEW, Uri.parse(url)), flags));
        manager.updateAppWidget(id, v);
    }
}
