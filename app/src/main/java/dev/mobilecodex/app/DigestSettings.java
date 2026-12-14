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
    private boolean english() { return AppLanguage.locale(this).getLanguage().equals("en"); }
    private String tr(String zh,String en) { return english() ? en : zh; }

    private int id;
    private SharedPreferences prefs;
    private LinearLayout form;
    private EditText title, url, fields, key, manual, taskLink, work;
    private Spinner frequency;
    private TimePicker time;
    private boolean created;
    private long pendingSince;
    private boolean returning;
    private AlertDialog bindingDialog;
    private TextView pendingNote;
    private TextView preview;
    private DigestEditor editor;
    private boolean confirmedRemoval;
    private CheckBox custom, strict;
    private String sample = "", source = "";
    private long sampled;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = getIntent().getIntExtra("id",-1);
        if (id < 0) { finish(); return; }
        prefs = DigestWidget.prefs(this,id);
        setTitle(tr("每日卡片", "Daily card"));
        ScrollView scroll = new ScrollView(this);
        form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(18 * getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad,pad,pad);
        scroll.addView(form);
        String oldKey = prefs.getString("key","保研");
        title = input(tr("卡片名称", "Card name"),prefs.getString("title",prefs.contains("key") ? oldKey : ""),1);
        url = input(tr("页面链接（新建任务时可留空）", "Page link (optional for new tasks)"),prefs.getString("url",""),2);
        taskLink = input(tr("已有任务或任务对话链接（可选）", "Existing task or task chat link (optional)"),
            prefs.getString("taskLink",""),2);
        Button bind = button(tr("匹配已有任务的页面", "Find page for existing task"),v -> {
            if (!DigestBinding.taskLink(value(taskLink))) {
                taskLink.setError(tr("请粘贴 ChatGPT 任务或对话链接", "Paste a ChatGPT task or conversation URL"));
                return;
            }
            startActivityForResult(new Intent(this,DigestTask.class).putExtra("lookup",value(taskLink)),23);
        });
        custom = new CheckBox(this);
        custom.setText(tr("使用自定义桌面摘要", "Use a custom daily summary"));
        custom.setId(501);
        custom.setChecked(prefs.getBoolean("custom",!prefs.contains("url")));
        if (DigestFilter.daily(oldKey) && prefs.getBoolean("custom",false) && prefs.contains("key"))
            custom.setVisibility(View.GONE);
        form.addView(custom);
        key = input(tr("原版通知关键词（保研卡填“保研”）", "Notification keyword (use 保研 for admissions)"),oldKey,1);
        TextView hint = new TextView(this);
        hint.setPadding(0,pad,0,0);
        form.addView(hint);
        fields = input(tr("今日推进\n待确认\n报名截止日期=截止", "Progress\nPending\nApplication deadline=Deadline"),prefs.getString("fields",""),6);
        fields.setMinLines(3);
        editor = new DigestEditor(this,prefs,state);
        form.addView(editor);
        strict = new CheckBox(this);
        strict.setId(502);
        strict.setText(tr("严格核对关键字数量、名称、顺序和正文上限（仅显示部分字段时请关闭）", "Require exact keyword count, names, order and limits. Turn off to show a subset."));
        strict.setChecked(prefs.getBoolean("strict",false));
        Button read = button(tr("从页面读取并选择字段", "Select keywords from page"),v -> {
            String link = value(url);
            if (!DigestPage.valid(link)) { message(tr("请填写 ChatGPT Space 页面链接", "Enter a ChatGPT Space page link")); return; }
            startActivityForResult(new Intent(this,DigestPage.class).putExtra("id",id)
                .putExtra("preview",link),21);
        });
        Button template = button(tr("复制给 GPT 的字段模板", "Copy template for GPT"),v -> {
            try {
                String text = DigestFields.template(editor.spec(false),editor.limits(),english());
                getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(tr("每日卡片", "Daily card"),text));
                message(tr("已复制，发给 GPT 并指定要更新的页面", "Copied. Send to GPT with the page link."));
            } catch (IllegalArgumentException e) { message(validationMessage(e)); }
        });
        preview = new TextView(this);
        preview.setTextSize(16);
        preview.setPadding(pad,pad,pad,pad);
        preview.setBackgroundColor(0xffe6f4ef);
        preview.setTextColor(0xff15463a);
        form.addView(preview);
        button(tr("预览并检查字段", "Preview and check keywords"),v -> showPreview());
        button(tr("高级选项", "Advanced options"),v -> {
            boolean expand = manual.getVisibility()!=View.VISIBLE;
            manual.setVisibility(expand ? View.VISIBLE : View.GONE);
            strict.setVisibility(expand && custom.isChecked() ? View.VISIBLE : View.GONE);
        });
        form.addView(strict);
        manual = input(tr("可选 · 手动填写今日内容", "Optional manual entry for today"), "",4);
        manual.setVisibility(state!=null && state.getBoolean("advanced") ? View.VISIBLE : View.GONE);
        manual.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(500)});
        button(tr("保存卡片", "Save card"),v -> save(false));
        LinearLayout scheduleForm = new LinearLayout(this);
        scheduleForm.setOrientation(LinearLayout.VERTICAL);
        TextView scheduleLabel = new TextView(this);
        scheduleLabel.setText(tr("新建定时任务 · 北京时间", "New task · Beijing time"));
        scheduleForm.addView(scheduleLabel);
        frequency = new Spinner(this);
        frequency.setId(701);
        String[] periods = {tr("每天", "Every day"),tr("每周一至周五", "Weekdays"),tr("每周一", "Every Monday"),tr("每周二", "Every Tuesday"),tr("每周三", "Every Wednesday"),tr("每周四", "Every Thursday"),tr("每周五", "Every Friday"),tr("每周六", "Every Saturday"),tr("每周日", "Every Sunday")};
        frequency.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,periods));
        scheduleForm.addView(frequency);
        time = new TimePicker(this);
        time.setId(702);
        time.setIs24HourView(true);
        time.setHour(8);
        time.setMinute(0);
        scheduleForm.addView(time);
        work = new EditText(this);
        work.setId(703);
        work.setMinLines(3);
        work.setHint(tr("任务说明（可选，如需查询的来源）", "Task details or sources (optional)"));
        scheduleForm.addView(work);
        form.addView(scheduleForm);
        Button task = button(tr("新建 · 复制指令并打开 ChatGPT", "New · Copy request and open ChatGPT"),v -> save(true));
        pendingNote=new TextView(this);
        pendingNote.setText(tr("在 ChatGPT 新对话中粘贴并发送。创建完成后，复制回复中的页面链接并切回此处确认绑定。",
            "Paste and send in a new chat. Copy the returned page link and switch back to confirm the page."));
        form.addView(pendingNote);
        Button paste=button(tr("从剪贴板绑定页面","Bind page from clipboard"),v -> showBindingDialog(true));
        if (state!=null) {
            pendingSince=state.getLong("pendingSince");
            returning=state.getBoolean("returning");
        }
        TextView note = new TextView(this);
        note.setText(tr("首次在内置页面登录并读取成功后开始后台刷新。通知使用权可读取全部通知，仅原版通知模式需要。", "Background updates start after the first successful page read. Notification mode requires access to all notifications."));
        form.addView(note);
        Button access = button(tr("通知使用权", "Notification access"),v -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
            catch (ActivityNotFoundException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        });
        Runnable mode = () -> {
            boolean page = custom.isChecked();
            task.setVisibility(page || DigestFilter.daily(value(key)) ? View.VISIBLE : View.GONE);
            scheduleForm.setVisibility(task.getVisibility());
            pendingNote.setVisibility(task.getVisibility());
            paste.setVisibility(task.getVisibility());
            bind.setVisibility(page ? View.VISIBLE : View.GONE);
            taskLink.setVisibility(bind.getVisibility());
            editor.setVisibility(page ? View.VISIBLE : View.GONE);
            fields.setVisibility(page ? View.GONE : View.VISIBLE);
            hint.setVisibility(page ? View.GONE : View.VISIBLE);
            hint.setText(tr("每行一个字段，留空显示全部。保研日报固定为政策、任务两项，每项最多 18 个字符。", "One field per line. Leave blank to show all. Admissions uses 政策 and 任务, up to 18 characters each."));
            strict.setVisibility(page && manual.getVisibility()==View.VISIBLE ? View.VISIBLE : View.GONE);
            key.setVisibility(page ? View.GONE : View.VISIBLE);
            access.setVisibility(page && !DigestFilter.daily(prefs.getString("key","")) ? View.GONE : View.VISIBLE);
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
        state.putBoolean("advanced",manual.getVisibility()==View.VISIBLE);
        state.putLong("pendingSince",pendingSince);
        state.putBoolean("returning",returning || pendingSince>0);
        editor.saveDraft(state);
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

    private String validationMessage(IllegalArgumentException error) {
        String detail=error.getMessage();
        return "请检查空白、重复字段或特殊符号".equals(detail) && english()
            ? "Check for empty or duplicate keywords and reserved characters" : detail;
    }

    private void message(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }
    private String value(EditText edit) { return edit.getText().toString().trim(); }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==23 && result==RESULT_OK && data!=null) {
            String page=data.getStringExtra("link");
            if (!DigestPage.valid(page)) return;
            url.setText(page);
            pendingSince=0;
            showPreview();
            message(tr("已填入页面链接，核对后保存卡片", "Page filled in. Check it and save the card."));
            return;
        }
        if (request!=21 || result!=RESULT_OK || data==null) return;
        sample=data.getStringExtra("body");
        source=data.getStringExtra("url");
        sampled=System.currentTimeMillis();
        showPreview();
        Map<String,String> selected;
        try { selected=DigestFields.selection(editor.spec(true)); }
        catch (IllegalArgumentException e) { message(validationMessage(e)); return; }
        Set<String> names=new LinkedHashSet<>(selected.keySet());
        names.addAll(DigestFields.rows(sample).keySet());
        String[] labels=names.toArray(new String[0]);
        boolean[] checked=new boolean[labels.length];
        for (int i=0;i<labels.length;i++) checked[i]=selected.isEmpty() || selected.containsKey(labels[i]);
        new AlertDialog.Builder(this).setTitle(tr("选择要显示的字段", "Choose fields to display"))
            .setMultiChoiceItems(labels,checked,(dialog,i,on) -> checked[i]=on)
            .setNegativeButton(tr("取消", "Cancel"),null)
            .setPositiveButton(tr("应用", "Apply"),(dialog,which) -> {
                List<String> lines=new ArrayList<>();
                for (int i=0;i<labels.length;i++) {
                    if (!checked[i]) continue;
                    String name=labels[i], alias=selected.getOrDefault(name,name);
                    lines.add(name.equals(alias) ? name : name+"="+alias);
                }
                if (lines.isEmpty()) { message(tr("请至少选择一项", "Select at least one field")); return; }
                editor.importRows(DigestFields.selection(String.join("\n",lines)));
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
            if (DigestFilter.daily(prefs.getString("key","")) && !prefs.getBoolean("manual",false))
                body = DigestFilter.stripDate(body);
            String spec = custom.isChecked() ? editor.spec(false) : value(fields);
            String limits = custom.isChecked() ? editor.limits() : "";
            String text=DigestFields.display(body,spec,limits,english());
            if (body.isEmpty() && spec.isEmpty()) text=tr("尚未读取当天页面", "No page loaded for today");
            if (!value(manual).isEmpty()) text=value(manual);
            if (custom.isChecked() && strict.isChecked() && !body.isEmpty() && value(manual).isEmpty()
                    && !DigestFields.matchesConfig(body,spec,limits))
                text=tr("页面字段或正文与配置不符，请核对名称、顺序和内容", "Check the page keywords, order and value lengths");
            preview.setText(value(title)+"\n"+text);
        } catch (IllegalArgumentException e) { preview.setText(validationMessage(e)); }
    }

    private void launchChat(String request) {
        ClipboardManager clipboard=getSystemService(ClipboardManager.class);
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("WelWish",request));
        } catch (SecurityException denied) {
            message(tr("无法复制指令，请检查剪贴板权限","Check clipboard access and try again."));
            return;
        }
        pendingNote.setText(tr("等待绑定。复制回复的页面链接后返回，在弹窗中确认绑定。",
            "Waiting for a page. Copy the reply link and return. Confirm the page in the dialog."));
        pendingSince=System.currentTimeMillis();
        returning=false;
        Intent open=new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://chatgpt.com/"));
        try {
            startActivity(open.setPackage("com.openai.chatgpt"));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            try {
                startActivity(open.setPackage(null));
            } catch (ActivityNotFoundException | SecurityException missing) {
                message(tr("指令已复制，请手动打开 ChatGPT","Request copied. Open ChatGPT manually."));
            }
        }
    }

    @Override protected void onPause() {
        if (pendingSince>0) returning=true;
        if (bindingDialog!=null) bindingDialog.dismiss();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        checkReturn();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) checkReturn();
    }

    private void checkReturn() {
        if (!returning || pendingSince==0 || !hasWindowFocus() || isFinishing()) return;
        pendingNote.postDelayed(() -> {
            if (returning && pendingSince>0 && hasWindowFocus()) showBindingDialog(false);
        },250);
    }

    private void showBindingDialog(boolean explicit) {
        if (isFinishing() || isDestroyed() || bindingDialog!=null) return;
        returning=false;
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*getResources().getDisplayMetrics().density);
        box.setPadding(pad,pad,pad,0);
        TextView label=new TextView(this);
        label.setText(value(title));
        box.addView(label);
        EditText address=new EditText(this);
        address.setHint(tr("粘贴 ChatGPT 私人页面链接","Paste the private ChatGPT page URL"));
        address.setMaxLines(4);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(address);
        Button refresh=new Button(this);
        refresh.setText(tr("重新读取剪贴板","Read clipboard again"));
        box.addView(refresh);
        refresh.setOnClickListener(v -> fillPage(address,true));
        bindingDialog=new AlertDialog.Builder(this)
            .setTitle(tr("绑定页面","Bind page"))
            .setView(box)
            .setNegativeButton(tr("稍后绑定","Later"),null)
            .setPositiveButton(tr("确认绑定","Confirm binding"),null)
            .setOnDismissListener(dialog -> bindingDialog=null)
            .create();
        bindingDialog.setOnShowListener(d -> {
            AlertDialog dialog=(AlertDialog)d;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String page=DigestBinding.pageFromClipboard(value(address),value(url));
                if (page==null) {
                    address.setError(tr("请检查页面链接是否有效且与卡片地址一致","Check the private page URL and card address."));
                    return;
                }
                if (!value(taskLink).isEmpty()) {
                    message(tr("已有任务链接，请使用匹配已有任务。","Use Find page for existing task for the linked task."));
                    return;
                }
                pendingSince=0;
                url.setText(page);
                dialog.dismiss();
                created=true;
                save(false);
                created=false;
            });
            address.postDelayed(() -> {
                if (dialog.isShowing() && value(address).isEmpty()) fillPage(address,explicit);
            },300);
        });
        bindingDialog.show();
    }

    private void fillPage(EditText address,boolean explicit) {
        String page=null;
        try {
            ClipData clip=getSystemService(ClipboardManager.class).getPrimaryClip();
            if (clip!=null && clip.getItemCount()==1) {
                ClipData.Item item=clip.getItemAt(0);
                CharSequence text=item.getText();
                if (text==null && item.getUri()!=null) text=item.getUri().toString();
                String raw=text==null ? "" : text.toString();
                page=explicit ? DigestBinding.pageFromClipboard(raw,value(url))
                    : DigestBinding.copiedPage(raw,value(url),pendingSince,clip.getDescription().getTimestamp());
            }
        } catch (SecurityException denied) {
            address.setError(tr("剪贴板不可用，请粘贴链接","Clipboard unavailable. Paste the link."));
            return;
        }
        if (page!=null) {
            address.setText(page);
            address.setError(null);
        } else if (explicit) {
            address.setError(tr("未读取到匹配的私人页面链接，请粘贴链接","No matching private page URL. Paste the link."));
        }
    }

    private void save(boolean createTask) {
        boolean page=custom.isChecked();
        String link=value(url), word=page ? "" : value(key);
        if (value(title).isEmpty()) { message(tr("请填写卡片名称", "Enter a card name")); return; }
        boolean admissions = page && DigestFilter.daily(prefs.getString("key",""))
            && link.equals(prefs.getString("url",""));
        if (admissions) word = prefs.getString("key","");
        boolean autoPage = createTask && page && link.isEmpty();
        if (page && !value(taskLink).isEmpty() && !DigestBinding.taskLink(value(taskLink))) {
            taskLink.setError(tr("请检查任务链接", "Check the task link")); return;
        }
        if (page && !createTask && link.isEmpty() && !value(taskLink).isEmpty()) {
            startActivityForResult(new Intent(this,DigestTask.class).putExtra("lookup",value(taskLink)),23);
            return;
        }
        if (page ? !autoPage && !admissions && !DigestPage.valid(link) : word.isEmpty() || !link.matches("https://chatgpt[.]com/(space|c)/[a-zA-Z0-9_-]+/?")) {
            message(tr("请检查链接和关键词", "Check the link and keyword")); return;
        }
        String spec;
        try {
            spec = page ? editor.spec(false) : value(fields);
            DigestFields.selection(spec);
        }
        catch (IllegalArgumentException e) { message(validationMessage(e)); return; }
        if (page && !created && !confirmedRemoval && !editor.removed().isEmpty()) {
            new AlertDialog.Builder(this).setTitle(tr("保存后将移除以下关键字", "Saving will remove these keywords"))
                .setMessage(editor.removed()).setNegativeButton(tr("取消", "Cancel"),null)
                .setPositiveButton(tr("继续保存", "Continue saving"),(dialog,which) -> {
                    confirmedRemoval=true;
                    save(createTask);
                    confirmedRemoval=false;
                }).show();
            return;
        }
        String limits = page ? editor.limits() : "";
        String displaySpec = spec;
        if (createTask) {
            if ((!autoPage && !DigestPage.valid(link)) || (!page && !DigestFilter.daily(word))) {
                message(tr("请先关联 ChatGPT 页面", "Link a ChatGPT page first")); return;
            }
            if (page && spec.isEmpty()) {
                String body=hasSample() ? sample : link.equals(prefs.getString("url","")) && prefs.getBoolean("custom",false)
                    ? prefs.getString("body","") : "";
                spec=String.join("\n",DigestFields.rows(body).keySet());
                limits = String.join(",",Collections.nCopies(DigestFields.rows(body).size(),String.valueOf(editor.defaultLimit())));
                if (spec.isEmpty()) { message(tr("请先填写字段或从页面读取字段", "Enter keywords or read them from the page")); return; }
            }
        }
        boolean check = page && strict.isChecked();
        if (createTask && page) {
            try { DigestFields.template(spec,limits,english()); }
            catch (IllegalArgumentException error) { message(error.getMessage()); return; }
        }
        if (check && spec.isEmpty()) { message(tr("严格核对需要先填写字段", "Enter keywords to enable strict checks")); return; }
        if (check && hasSample() && !DigestFields.matchesConfig(sample,spec,limits)) {
            message(tr("页面与配置不符，请核对字段或关闭严格核对后选择部分字段", "Check the page or turn off strict checks to select a subset")); return;
        }
        if (createTask) {
            if (page && !value(taskLink).isEmpty()) {
                message(tr("已有任务请点保存卡片。新建前请清空任务链接。", "Save the linked card or clear the task link before creating another task."));
                return;
            }
            time.clearFocus();
            String schedule = frequency.getSelectedItem()+String.format(Locale.ROOT," %02d:%02d",time.getHour(),time.getMinute());
            String instructions = value(work);
            if (instructions.isEmpty()) instructions = tr("按卡片名称和关键字核查当天信息，无法确认时填待核实。",
                "Check today's facts for the card title and keywords. Use 待核实 when unknown.");
            launchChat(DigestBinding.request(value(title),link,spec,page,schedule,instructions,limits,english()));
            return;
        }
        SharedPreferences.Editor edit=prefs.edit();

        if (!link.equals(prefs.getString("url","")) || !word.equals(prefs.getString("key",""))
                || page!=prefs.getBoolean("custom",false)) edit.clear();
        if (page) edit.putString("taskLink",value(taskLink));
        if (created) edit.putBoolean("pageSync",true);
        edit.putBoolean("custom",page).putString("key",word).putString("url",link)
            .putString("title",value(title)).putString("fields",check ? spec : displaySpec).putBoolean("strict",check);
        if (page) edit.putString("limits",limits).putInt("defaultLimit",editor.defaultLimit());
        else edit.remove("limits");
        if (hasSample()) edit.putBoolean("pageSync",true).putBoolean("page",true)
            .putBoolean("manual",false).putString("body",sample).putLong("time",sampled).remove("problem");
        if (!value(manual).isEmpty()) edit.putBoolean("page",false).putBoolean("manual",true)
            .putString("body",value(manual)).putLong("time",System.currentTimeMillis());
        edit.apply();
        if (created) message(tr("页面已绑定，卡片已保存","Page linked and card saved"));
        if (!page) DigestListener.refresh(this);
        DigestWidget.draw(this,id);
        if (value(manual).isEmpty()) DigestPageJob.schedule(this,id);
        finish();
    }
}
