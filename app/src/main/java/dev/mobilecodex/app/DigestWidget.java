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
        SharedPreferences prefs = c.getSharedPreferences("digest_" + id, Context.MODE_PRIVATE);
        migrateAdmissions(prefs);
        return prefs;
    }

    // Keep the notification key so the existing two-line task can still supply updates.
    static void migrateAdmissions(SharedPreferences prefs) {
        if (prefs.getBoolean("custom",false) || !DigestFilter.daily(prefs.getString("key",""))
                || prefs.getString("url","").isEmpty()) return;
        String spec = prefs.getString("fields","");
        if (spec.isBlank()) spec = "政策\n任务";
        int count = DigestFields.selection(spec).size();
        prefs.edit().putBoolean("custom",true)
            .putString("fields",spec)
            .putString("limits",String.join(",",Collections.nCopies(count,"18")))
            .putInt("defaultLimit",18).apply();
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            for (int id : ids(context)) {
                draw(context,id);
                DigestPageJob.schedule(context,id);
            }
            return;
        }
        super.onReceive(context,intent);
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

    static boolean usesPage(SharedPreferences s) {
        return s.getBoolean("custom",false) || DigestFilter.daily(s.getString("key",""));
    }

    static void clearInvalidDigest(SharedPreferences s) {
        String key = s.getString("key", "");
        if (!s.getBoolean("page",false) && !s.getBoolean("custom",false) && DigestFilter.daily(key) && !s.getBoolean("manual", false) && s.contains("body")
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
        v.setTextViewText(R.id.digest_title, s.getString("title", s.getString("key", c.getString(R.string.digest_name))));
        v.setInt(R.id.digest_body, "setMaxLines", Math.max(small ? 2 : 4, (manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)-78)/19));
        boolean zh = s.getBoolean("custom",false) || "保研".equals(s.getString("key", "")) || "zh".equals(Locale.getDefault().getLanguage());
        boolean pageMode = usesPage(s) && DigestPage.valid(url);
        boolean page = pageMode && s.getBoolean("page",false);
        boolean today = pageMode ? DigestFilter.current(time,System.currentTimeMillis()) : android.text.format.DateUtils.isToday(time);
        boolean cachedAdmission = DigestFilter.daily(s.getString("key","")) && s.contains("body");
        boolean manual = s.getBoolean("manual", false);
        boolean seen = android.text.format.DateUtils.isToday(s.getLong("seen", 0));
        boolean english = AppLanguage.locale(c).getLanguage().equals("en");
        String status;
        if (url.isEmpty()) status = c.getString(R.string.digest_start);
        else if (today && (enabled || manual || page || cachedAdmission)) {
            status = s.getString("body", "");
            if (!manual && (pageMode || DigestFilter.daily(s.getString("key","")))) status = DigestFields.display(status,s.getString("fields",""),s.getString("limits",""),english);
        }
        else if (pageMode) {
            status = s.getString("problem","点此打开页面并同步今日摘要");
            if (time > 0) status += "\n上次内容 "+DigestFields.date(time)+"\n"+(manual ? s.getString("body","") : DigestFields.display(s.getString("body",""),s.getString("fields",""),s.getString("limits",""),english));
        }
        else if (!enabled) status = zh ? "请在设置中开启通知使用权" : c.getString(R.string.digest_off);
        else if (!DigestListener.connected()) status = zh ? "通知服务未连接，点设置重新连接" : "Listener offline. Open setup to reconnect.";
        else if (seen) status = zh ? "今日未匹配到日报，点卡片查看页面" : "No keyword match. Tap for the report.";
        else status = zh ? "今日未收到摘要，点卡片看日报" : "No digest received today. Tap for the report.";
        v.setTextViewText(R.id.digest_body, status);
        if (zh || pageMode) v.setTextViewText(R.id.digest_edit, "设置");
        v.setTextViewText(R.id.digest_time, !today || (!enabled && !manual && !page && !cachedAdmission) ? "" :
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
