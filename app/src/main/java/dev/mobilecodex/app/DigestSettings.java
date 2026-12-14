package dev.mobilecodex.app;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;

public class DigestSettings extends Activity {
    private int id;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getIntExtra("id", -1);
        if (id < 0) { finish(); return; }
        setTitle(R.string.digest_name);
        SharedPreferences s = DigestWidget.prefs(this, id);
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(20 * getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, pad);
        scroll.addView(form);
        EditText key = new EditText(this);
        key.setHint(R.string.digest_keyword);
        key.setSingleLine();
        key.setText(s.getString("key", getString(R.string.digest_default)));
        form.addView(key);
        EditText url = new EditText(this);
        url.setHint(R.string.digest_url);
        url.setText(s.getString("url", ""));
        form.addView(url);
        TextView note = new TextView(this);
        note.setText(R.string.digest_privacy);
        note.setPadding(0, pad, 0, pad);
        form.addView(note);
        Button access = new Button(this);
        access.setText(R.string.digest_access);
        access.setOnClickListener(v -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
            catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        form.addView(access);
        boolean zh = "保研".equals(key.getText().toString()) || "zh".equals(java.util.Locale.getDefault().getLanguage());
        if (zh) {
            setTitle("每日情报");
            key.setHint("通知关键词");
            url.setHint("ChatGPT 页面链接");
            note.setText("保研日报优先从已登录的页面读取。点桌面卡片打开并登录，通知权限可选。启用通知会授予读取全部通知的权限。摘要仅保存在本机。");
            access.setText("通知使用权");
        }
        EditText summary = new EditText(this);
        summary.setHint(zh ? "可选：粘贴今日摘要，留空则自动接收" : "Optional: paste today's digest");
        summary.setMaxLines(5);
        summary.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        form.addView(summary);
        Button save = new Button(this);
        save.setText(zh ? "保存并补读" : "Save and refresh");
        save.setOnClickListener(v -> {
            String link = url.getText().toString().trim();
            String word = key.getText().toString().trim();
            if (word.isEmpty() || !link.matches("https://chatgpt[.]com/(space|c)/[a-zA-Z0-9_-]+/?")) {
                Toast.makeText(this, R.string.digest_invalid, Toast.LENGTH_LONG).show();
                return;
            }
            if (!word.equals(s.getString("key", "")) || !link.equals(s.getString("url", "")))
                s.edit().clear().putString("key", word).putString("url", link).apply();
            DigestListener.refresh(this);
            String body = summary.getText().toString().trim();
            if (!body.isEmpty()) s.edit().putBoolean("page",false).putBoolean("manual", true).putString("body", body)
                .putLong("time", System.currentTimeMillis()).apply();
            DigestWidget.draw(this, id);
            if (body.isEmpty()) DigestPageJob.schedule(this,id);
            finish();
        });
        form.addView(save);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        if (id >= 0) DigestWidget.draw(this, id);
    }
}
