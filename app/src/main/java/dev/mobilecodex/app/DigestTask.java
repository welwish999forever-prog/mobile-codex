package dev.mobilecodex.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import android.widget.*;
import org.json.JSONObject;
import java.util.Locale;

public final class DigestTask extends Activity {
    private boolean english() { return AppLanguage.locale(this).getLanguage().equals("en"); }
    private String tr(String zh,String en) { return english() ? en : zh; }

    private WebView web;
    private TextView status;
    private Button submit;
    private String prompt;
    private boolean sent;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle(tr("新建 GPT 定时任务", "New GPT schedule"));
        String link = getIntent().getStringExtra("link");
        if (!DigestPage.valid(link)) { finish(); return; }
        if (state != null && state.getString("prompt") != null) {
            prompt = state.getString("prompt");
            sent = state.getBoolean("sent");
            openChat();
            return;
        }
        String name = getIntent().getStringExtra("title");
        String spec = getIntent().getStringExtra("spec");
        boolean custom = getIntent().getBooleanExtra("custom",true);
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16*getResources().getDisplayMetrics().density);
        form.setPadding(pad,pad,pad,pad);
        scroll.addView(form);
        TextView topic = new TextView(this);
        topic.setTextSize(19);
        topic.setText(name+tr(" · 北京时间", " · Beijing time"));
        form.addView(topic);
        Spinner frequency = new Spinner(this);
        frequency.setId(701);
        String[] periods = {tr("每天", "Every day"),tr("每周一至周五", "Weekdays"),tr("每周一", "Every Monday"),tr("每周二", "Every Tuesday"),tr("每周三", "Every Wednesday"),tr("每周四", "Every Thursday"),tr("每周五", "Every Friday"),tr("每周六", "Every Saturday"),tr("每周日", "Every Sunday")};
        frequency.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,periods));
        form.addView(frequency);
        TimePicker time = new TimePicker(this);
        time.setId(702);
        time.setIs24HourView(true);
        time.setHour(8);
        time.setMinute(0);
        form.addView(time);
        EditText work = new EditText(this);
        work.setId(703);
        work.setMinLines(3);
        work.setHint(tr("每次需要 GPT 检查哪些来源、完成哪些工作？", "What should GPT check and do each time?"));
        form.addView(work);
        Button review = new Button(this);
        review.setText(tr("预览任务指令", "Preview instructions"));
        form.addView(review);
        review.setOnClickListener(v -> {
            String instructions = work.getText().toString().trim();
            if (instructions.isEmpty()) { work.setError(tr("请填写任务内容", "Enter task instructions")); return; }
            String schedule = frequency.getSelectedItem()+String.format(Locale.ROOT," %02d:%02d",time.getHour(),time.getMinute());
            String draft = DigestFields.taskPrompt(name,link,spec,custom,schedule,instructions,getIntent().getStringExtra("limits"),english());
            new AlertDialog.Builder(this).setTitle(tr("确认页面、字段和提醒时间", "Confirm page, keywords and time"))
                .setMessage(draft).setNegativeButton(tr("修改", "Edit"),null)
                .setPositiveButton(tr("进入内置 ChatGPT", "Open ChatGPT in app"),(dialog,which) -> { prompt=draft; openChat(); }).show();
        });
        setContentView(scroll);
    }

    private void openChat() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setPadding(24,12,24,12);
        status.setText(sent ? tr("请在聊天记录核对任务，避免重复发送", "Check the chat before resending.") : tr("请确认登录账号，在空白新对话中点发送。以 ChatGPT 的任务确认卡为准。", "Confirm your account and send in an empty chat. Verify the task confirmation card."));
        box.addView(status);
        LinearLayout controls = new LinearLayout(this);
        submit = new Button(this);
        submit.setText(tr("发送创建指令", "Send request"));
        submit.setEnabled(!sent);
        submit.setOnClickListener(v -> send());
        controls.addView(submit,new LinearLayout.LayoutParams(0,-2,1));
        Button copy = new Button(this);
        copy.setText(tr("复制指令", "Copy request"));
        copy.setOnClickListener(v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(tr("定时任务", "Scheduled task"),prompt));
            status.setText(tr("已复制，可在下方输入框粘贴并发送。请避免重复提交。", "Copied. Paste in the chat below and send once."));
        });
        controls.addView(copy);
        box.addView(controls);
        web = new WebView(this);
        box.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(box);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!"https".equals(u.getScheme())) return true;
                if (!request.isForMainFrame()) return false;
                return !java.util.Arrays.asList("chatgpt.com","auth.openai.com","auth0.openai.com",
                    "accounts.google.com","login.live.com","login.microsoftonline.com","appleid.apple.com").contains(u.getHost());
            }
            @Override public void onPageFinished(WebView view,String url) {
                setTitle(Uri.parse(url).getHost());
            }
        });
        web.loadUrl("https://chatgpt.com/");
    }

    private void send() {
        if (sent) return;
        submit.setEnabled(false);
        String script = """
            ((value) => {
              if (location.origin !== 'https://chatgpt.com' || location.pathname !== '/' ||
                  document.querySelector('[data-message-author-role]')) return false;
              const box = document.querySelector('#prompt-textarea');
              if (!box || !box.isContentEditable || box.innerText.trim()) return false;
              box.focus();
              return document.execCommand('insertText', false, value);
            })
            """;
        web.evaluateJavascript(script+"("+JSONObject.quote(prompt)+")",result -> {
            if (!"true".equals(result)) {
                status.setText(tr("请先登录并打开空白对话，或复制指令手动粘贴。", "Sign in and open an empty chat, or copy and paste manually."));
                submit.setEnabled(true);
                return;
            }
            web.postDelayed(this::sendIfUnchanged,650);
        });
    }

    private void sendIfUnchanged() {
        if (isFinishing() || isDestroyed() || !hasWindowFocus()) return;
        String script = """
            ((value) => {
              if (location.origin !== 'https://chatgpt.com' || location.pathname !== '/') return false;
              const box = document.querySelector('#prompt-textarea');
              const button = document.querySelector('button[data-testid="send-button"]');
              const compact = s => s.replace(/\\s+/g,' ').trim();
              if (!box || compact(box.innerText)!==compact(value) || !button || button.disabled) return false;
              button.click();
              return true;
            })
            """;
        web.evaluateJavascript(script+"("+JSONObject.quote(prompt)+")",result -> {
            sent = "true".equals(result);
            status.setText(sent ? tr("已点击发送，等待 ChatGPT 确认任务和下次运行时间", "Sent. Waiting for schedule confirmation and next run time.") : tr("请核对下方输入框，手动点击发送", "Check the input below and tap Send."));
            if (sent) web.postDelayed(this::inspectReply,2500);
        });
    }

    private int checks;
    private void inspectReply() {
        if (isFinishing() || isDestroyed() || ++checks>36) return;
        web.evaluateJavascript("""
            (() => {
              if (location.origin !== 'https://chatgpt.com') return false;
              const reply = document.querySelector('[data-message-author-role="assistant"]');
              if (!reply || document.querySelector('[data-testid="stop-button"]')) return false;
              return reply.innerText.includes('定时任务已创建') ? 2 : 1;
            })()
            """,result -> {
                if ("2".equals(result)) status.setText(tr("ChatGPT 回复已创建，请核对任务确认卡和下次运行时间。", "Check the confirmation card and next run time."));
                else if ("1".equals(result)) status.setText(tr("已收到回复，请核对创建结果和执行时间。", "Reply received. Verify creation and schedule."));
                else web.postDelayed(this::inspectReply,2500);
            });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("prompt",prompt);
        state.putBoolean("sent",sent);
    }

    @Override protected void onDestroy() {
        if (web!=null) web.destroy();
        super.onDestroy();
    }
}
