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
        Button save = new Button(this);
        save.setText(R.string.digest_save);
        save.setOnClickListener(v -> {
            String link = url.getText().toString().trim();
            String word = key.getText().toString().trim();
            if (word.isEmpty() || !link.matches("https://chatgpt[.]com/(space|c)/[a-zA-Z0-9_-]+/?")) {
                Toast.makeText(this, R.string.digest_invalid, Toast.LENGTH_LONG).show();
                return;
            }
            if (!word.equals(s.getString("key", "")) || !link.equals(s.getString("url", "")))
                s.edit().clear().putString("key", word).putString("url", link).apply();
            DigestWidget.draw(this, id);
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
