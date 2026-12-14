package dev.mobilecodex.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import java.util.*;

public class DigestSettings extends Activity {
    private int id;
    private SharedPreferences prefs;
    private LinearLayout form;
    private EditText title, url, fields, key, manual;
    private TextView preview;
    private CheckBox custom, strict;
    private String sample = "", source = "";
    private long sampled;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getIntExtra("id",-1);
        if (id < 0) { finish(); return; }
        prefs = DigestWidget.prefs(this,id);
        setTitle("每日卡片");
        ScrollView scroll = new ScrollView(this);
        form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(18 * getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad,pad,pad);
        scroll.addView(form);
        String oldKey = prefs.getString("key","保研");
        title = input("卡片名称",prefs.getString("title",prefs.contains("key") ? oldKey : ""),1);
        url = input("ChatGPT 页面链接",prefs.getString("url",""),2);
        custom = new CheckBox(this);
        custom.setText("使用自定义桌面摘要");
        custom.setId(501);
        custom.setChecked(prefs.getBoolean("custom",!prefs.contains("url")));
        form.addView(custom);
        key = input("原版通知关键词（保研卡填“保研”）",oldKey,1);
        TextView hint = new TextView(this);
        hint.setPadding(0,pad,0,0);
        form.addView(hint);
        fields = input("今日推进\n待确认\n报名截止日期=截止",prefs.getString("fields",""),6);
        fields.setMinLines(3);
        TextView count = new TextView(this);
        form.addView(count);
        Runnable countFields = () -> {
            if (!custom.isChecked()) {
                count.setText(DigestFilter.daily(value(key)) ? "保研日报共 2 个字段，每项正文最多 18 个字符" : "");
                return;
            }
            try {
                int size = DigestFields.selection(value(fields)).size();
                count.setText((size == 0 ? "显示全部字段" : "已配置 " + size + " 个字段") + "，每项正文最多 70 个字符");
            } catch (IllegalArgumentException error) {
                count.setText(error.getMessage());
            }
        };
        android.text.TextWatcher counter = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable s) { countFields.run(); }
        };
        fields.addTextChangedListener(counter);
        key.addTextChangedListener(counter);
        strict = new CheckBox(this);
        strict.setId(502);
        strict.setText("严格核对页面字段数量、名称和顺序（仅显示部分字段时请关闭）");
        strict.setChecked(prefs.getBoolean("strict",false));
        form.addView(strict);
        Button read = button("从页面读取并选择字段",v -> {
            String link = value(url);
            if (!DigestPage.valid(link)) { message("请填写 ChatGPT Space 页面链接"); return; }
            startActivityForResult(new Intent(this,DigestPage.class).putExtra("id",id)
                .putExtra("preview",link),21);
        });
        Button template = button("复制给 GPT 的字段模板",v -> {
            try {
                String text = DigestFields.template(value(fields));
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("每日卡片",text));
                message("已复制，发给 GPT 并指定要更新的页面");
            } catch (IllegalArgumentException e) { message(e.getMessage()); }
        });
        preview = new TextView(this);
        preview.setTextSize(16);
        preview.setPadding(pad,pad,pad,pad);
        preview.setBackgroundColor(0xffe6f4ef);
        preview.setTextColor(0xff15463a);
        form.addView(preview);
        button("预览并检查字段",v -> showPreview());
        manual = input("可选 · 手动填写今日内容", "",4);
        manual.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        button("保存卡片",v -> save(false));
        Button task = button("保存并新建 GPT 定时任务",v -> save(true));
        TextView note = new TextView(this);
        note.setText("首次在内置页面登录并读取成功后开始后台刷新。通知使用权可读取全部通知，仅原版通知模式需要。");
        form.addView(note);
        Button access = button("通知使用权",v -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
            catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        Runnable mode = () -> {
            boolean page = custom.isChecked();
            task.setVisibility(page || DigestFilter.daily(value(key)) ? View.VISIBLE : View.GONE);
            countFields.run();
            strict.setVisibility(page ? View.VISIBLE : View.GONE);
            hint.setText(page ? "每行一个字段，按顺序填写。用“报名截止日期=截止”设置显示别名。留空显示全部。"
                : "每行一个字段，留空显示全部。保研日报按政策、任务排列。");
            key.setVisibility(page ? View.GONE : View.VISIBLE);
            access.setVisibility(page ? View.GONE : View.VISIBLE);
            read.setVisibility(page ? View.VISIBLE : View.GONE);
            template.setVisibility(read.getVisibility());
            showPreview();
        };
        strict.setOnCheckedChangeListener((v,checked) -> showPreview());
        custom.setOnCheckedChangeListener((v,checked) -> mode.run());
        if (state!=null) {
            sample=state.getString("sample","");
            source=state.getString("source","");
            sampled=state.getLong("sampled");
        }
        mode.run();
        setContentView(scroll);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("sample",sample);
        state.putString("source",source);
        state.putLong("sampled",sampled);
    }

    private EditText input(String hint,String initial,int lines) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        if (lines==1) edit.setSingleLine();
        else edit.setMaxLines(lines);
        edit.setText(initial);
        edit.setId(100+form.getChildCount());
        form.addView(edit);
        return edit;
    }

    private Button button(String text, View.OnClickListener handler) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(handler);
        form.addView(b);
        return b;
    }

    private void message(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    private String value(EditText edit) { return edit.getText().toString().trim(); }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=21 || result!=RESULT_OK || data==null) return;
        sample=data.getStringExtra("body");
        source=data.getStringExtra("url");
        sampled=System.currentTimeMillis();
        showPreview();
        Map<String,String> selected;
        try { selected=DigestFields.selection(value(fields)); }
        catch (IllegalArgumentException e) { message(e.getMessage()); return; }
        Set<String> names=new LinkedHashSet<>(selected.keySet());
        names.addAll(DigestFields.rows(sample).keySet());
        String[] labels=names.toArray(new String[0]);
        boolean[] checked=new boolean[labels.length];
        for (int i=0;i<labels.length;i++) checked[i]=selected.isEmpty() || selected.containsKey(labels[i]);
        new AlertDialog.Builder(this).setTitle("选择要显示的字段")
            .setMultiChoiceItems(labels,checked,(dialog,i,on) -> checked[i]=on)
            .setNegativeButton("取消",null)
            .setPositiveButton("应用",(dialog,which) -> {
                List<String> lines=new ArrayList<>();
                for (int i=0;i<labels.length;i++) {
                    if (!checked[i]) continue;
                    String name=labels[i], alias=selected.getOrDefault(name,name);
                    lines.add(name.equals(alias) ? name : name+"="+alias);
                }
                if (lines.isEmpty()) { message("请至少选择一项"); return; }
                fields.setText(String.join("\n",lines));
                showPreview();
            }).show();
    }

    private boolean hasSample() {
        return custom.isChecked() && source.equals(value(url)) && DigestFilter.current(sampled,System.currentTimeMillis());
    }

    private void showPreview() {
        String body=hasSample() ? sample : "";
        if (body.isEmpty() && value(url).equals(prefs.getString("url",""))
                && custom.isChecked()==prefs.getBoolean("custom",false)
                && DigestFilter.current(prefs.getLong("time",0),System.currentTimeMillis()))
            body=prefs.getString("body","");
        try {
            String text=DigestFields.display(body,value(fields));
            if (body.isEmpty()) text="尚未读取当天页面";
            if (!value(manual).isEmpty()) text=value(manual);
            if (custom.isChecked() && strict.isChecked() && !body.isEmpty() && value(manual).isEmpty()
                    && !DigestFields.matchesConfig(body,value(fields)))
                text="页面字段或正文与配置不符，请核对名称、顺序和内容";
            preview.setText(value(title)+"\n"+text);
        } catch (IllegalArgumentException e) { preview.setText(e.getMessage()); }
    }

    private void save(boolean createTask) {
        boolean page=custom.isChecked();
        String link=value(url), word=page ? "" : value(key);
        if (value(title).isEmpty()) { message("请填写卡片名称"); return; }
        if (page ? !DigestPage.valid(link) : word.isEmpty() || !link.matches("https://chatgpt[.]com/(space|c)/[a-zA-Z0-9_-]+/?")) {
            message("请检查链接和关键词"); return;
        }
        try { DigestFields.selection(value(fields)); }
        catch (IllegalArgumentException e) { message(e.getMessage()); return; }
        String spec=value(fields);
        if (createTask) {
            if (!DigestPage.valid(link) || (!page && !DigestFilter.daily(word))) {
                message("请先关联 ChatGPT 页面"); return;
            }
            if (page && spec.isEmpty()) {
                String body=hasSample() ? sample : link.equals(prefs.getString("url","")) && prefs.getBoolean("custom",false)
                    ? prefs.getString("body","") : "";
                spec=String.join("\n",DigestFields.rows(body).keySet());
                if (spec.isEmpty()) { message("请先填写字段或从页面读取字段"); return; }
            }
        }
        boolean check = page && strict.isChecked();
        if (createTask && page) {
            try { DigestFields.template(spec); }
            catch (IllegalArgumentException error) { message(error.getMessage()); return; }
        }
        if (check && spec.isEmpty()) { message("严格核对需要先填写字段"); return; }
        if (check && hasSample() && !DigestFields.matchesConfig(sample,spec)) {
            message("页面与配置不符，请核对字段或关闭严格核对后选择部分字段"); return;
        }
        SharedPreferences.Editor edit=prefs.edit();
        if (!link.equals(prefs.getString("url","")) || !word.equals(prefs.getString("key",""))
                || page!=prefs.getBoolean("custom",false)) edit.clear();
        edit.putBoolean("custom",page).putString("key",word).putString("url",link)
            .putString("title",value(title)).putString("fields",check ? spec : value(fields)).putBoolean("strict",check);
        if (hasSample()) edit.putBoolean("pageSync",true).putBoolean("page",true)
            .putBoolean("manual",false).putString("body",sample).putLong("time",sampled).remove("problem");
        if (!value(manual).isEmpty()) edit.putBoolean("page",false).putBoolean("manual",true)
            .putString("body",value(manual)).putLong("time",System.currentTimeMillis());
        edit.apply();
        if (!page) DigestListener.refresh(this);
        DigestWidget.draw(this,id);
        if (value(manual).isEmpty()) DigestPageJob.schedule(this,id);
        if (createTask) {
            startActivity(new Intent(this,DigestTask.class).putExtra("title",value(title))
                .putExtra("link",link).putExtra("spec",spec).putExtra("custom",page));
        }
        finish();
    }
}
