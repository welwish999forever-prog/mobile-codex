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
import java.util.List;
import java.util.UUID;
import android.content.Intent;
import org.json.JSONTokener;

public final class DigestTask extends Activity {
    private boolean english() { return AppLanguage.locale(this).getLanguage().equals("en"); }
    private String tr(String zh,String en) { return english() ? en : zh; }

    private WebView web;
    private TextView status;
    private Button submit;
    private String prompt;
    private boolean sent;

    private String lookup, token, link;
    private int attempts;
    private boolean sending;
    private String resumeUrl;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        lookup = getIntent().getStringExtra("lookup");
        link = getIntent().getStringExtra("link");
        if (lookup!=null) {
            if (!DigestBinding.taskLink(lookup)) { finish(); return; }
        } else {
            if (link==null || (!link.isEmpty() && !DigestPage.valid(link))) { finish(); return; }
            token = state==null ? UUID.randomUUID().toString() : state.getString("token");
            sent = state!=null && state.getBoolean("sent");
            resumeUrl = state==null ? null : state.getString("resumeUrl");
            prompt = DigestBinding.request(getIntent().getStringExtra("title"),link,
                getIntent().getStringExtra("spec"),getIntent().getBooleanExtra("custom",true),
                getIntent().getStringExtra("schedule"),getIntent().getStringExtra("instructions"),
                getIntent().getStringExtra("limits"),english(),token);
        }
        openChat();
    }

    private void openChat() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setPadding(24,12,24,12);
        status.setText(lookup!=null ? tr("打开任务详情后，点读取页面链接", "Open task details, then read links")
            : sent ? tr("请核对已有请求，避免重复发送", "Check the previous request before resending")
            : tr("登录后将在空白对话自动发送一次创建请求", "The request will be sent once in an empty chat after sign-in"));
        box.addView(status);
        LinearLayout controls = new LinearLayout(this);
        submit = new Button(this);
        submit.setText(tr("发送创建指令", "Send request"));
        submit.setEnabled(!sent);
        if (lookup!=null) submit.setText(tr("读取页面链接","Read page links"));
        submit.setOnClickListener(v -> {
            if (lookup!=null) findPage(false);
            else send();
        });
        controls.addView(submit,new LinearLayout.LayoutParams(0,-2,1));
        Button copy = new Button(this);
        copy.setText(tr("复制指令", "Copy request"));
        copy.setOnClickListener(v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(tr("定时任务", "Scheduled task"),prompt));
            if (!sent && !sending) {
                sending=true;
                submit.setEnabled(false);
                web.postDelayed(this::inspectReply,2500);
            }
            status.setText(tr("已复制，可在下方输入框粘贴并发送。请避免重复提交。", "Copied. Paste in the chat below and send once."));
        });
        if (lookup==null) controls.addView(copy);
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
                if (lookup!=null && lookup.equals(url)) view.postDelayed(() -> findPage(true),1800);
            }
        });
        web.loadUrl(lookup!=null ? lookup : sent && DigestBinding.taskLink(resumeUrl) ? resumeUrl : "https://chatgpt.com/");
        if (lookup==null) {
            if (sent) web.postDelayed(this::inspectReply,2000);
            else web.postDelayed(this::autoSend,1000);
        }
    }

    private void autoSend() {
        if (sent || sending || isFinishing() || isDestroyed()) return;
        if (++attempts>90) {
            status.setText(tr("请确认登录后点发送创建指令","Sign in, then tap Send request."));
            return;
        }
        web.evaluateJavascript("""
            location.origin==='https://chatgpt.com' && location.pathname==='/' &&
            !!document.querySelector('#prompt-textarea') &&
            !!document.querySelector('[data-testid="profile-button"],[data-testid="accounts-profile-button"],[data-testid="composer-plus-btn"]') &&
            !document.querySelector('[data-testid="login-button"],[data-message-author-role]')
            """,ready -> {
                if (isFinishing() || isDestroyed() || sent || sending) return;
                if ("true".equals(ready) && hasWindowFocus()) send();
                else web.postDelayed(this::autoSend,1200);
            });
    }

    private boolean choosing;

    private void findPage(boolean automatic) {
        if (isFinishing() || isDestroyed() || choosing) return;
        web.evaluateJavascript("""
            (() => {
              if (location.origin !== 'https://chatgpt.com') return '';
              const root = document.querySelector('[role="dialog"]') || document.querySelector('main');
              if (!root) return '';
              const values = [...root.querySelectorAll('a[href],textarea,input')].filter(el=>el.getClientRects().length)
                .map(el=>el.href || el.value || '');
              return [root.innerText,...values].join('\\n').slice(0,200000);
            })()
            """,raw -> {
                if (isFinishing() || isDestroyed() || choosing) return;
                List<String> pages = DigestBinding.pages(decode(raw));
                if (pages.isEmpty()) {
                    if (automatic) return;
                    status.setText(tr("未找到页面。展开任务说明再读取，或返回手填页面链接。",
                        "Open task instructions and retry, or go back and paste the page link."));
                    return;
                }
                choosing=true;
                new AlertDialog.Builder(this).setTitle(tr("确认绑定页面","Confirm linked page"))
                    .setOnDismissListener(dialog -> choosing=false)
                    .setItems(pages.toArray(new String[0]),(dialog,index) -> {
                        setResult(RESULT_OK,new Intent().putExtra("link",pages.get(index)));
                        finish();
                    }).setNegativeButton(android.R.string.cancel,null).show();
            });
    }

    private static String decode(String raw) {
        try {
            Object value = new JSONTokener(raw).nextValue();
            if (value instanceof String text) return text;
        } catch (Exception ignored) {}
        return "";
    }

    private void send() {
        if (sent || sending) return;
        sending = true;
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
                sending=false;
                attempts=91;
                submit.setEnabled(true);
                return;
            }
            web.postDelayed(this::sendIfUnchanged,650);
        });
    }

    private void sendIfUnchanged() {
        if (isFinishing() || isDestroyed()) return;
        if (!hasWindowFocus()) {
            status.setText(tr("请检查草稿并手动发送","Check the draft and send manually"));
            web.postDelayed(this::inspectReply,1500);
            return;
        }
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
            web.postDelayed(this::inspectReply,2500);
        });
    }

    private int checks;
    private void inspectReply() {
        if (isFinishing() || isDestroyed()) return;
        if (++checks>120) {
            status.setText(tr("尚未核实创建结果，请查看任务记录或手动绑定。","Check task history or bind manually."));
            return;
        }
        String script = """
            ((token) => {
              if (location.origin !== 'https://chatgpt.com' || document.querySelector('[data-testid="stop-button"]')) return '';
              const messages = [...document.querySelectorAll('[data-message-author-role]')];
              const start = messages.findIndex(m => m.dataset.messageAuthorRole==='user' && m.innerText.includes(token));
              if (start<0) return '';
              const reply = messages.slice(start+1).reverse().find(m=>m.dataset.messageAuthorRole==='assistant');
              return reply?.innerText || '';
            })
            """;
        web.evaluateJavascript(script+"("+JSONObject.quote(token)+")",raw -> {
            if (isFinishing() || isDestroyed()) return;
            String reply = decode(raw).trim().replaceAll("\\n\\s*\\n","\n");
            String page = DigestBinding.confirmedPage(reply,token,link);
            if (page!=null) {
                String chat = DigestBinding.taskLink(web.getUrl()) ? web.getUrl() : "";
                setResult(RESULT_OK,new Intent().putExtra("link",page).putExtra("taskLink",chat)
                    .putExtra("next",reply.substring(reply.lastIndexOf("NEXT ")+5)));
                finish();
                return;
            }
            if (!reply.isEmpty()) status.setText(tr("未能自动确认，请核对任务和页面链接，可返回手动绑定。",
                "Check the task and page link. You can go back to bind manually."));
            web.postDelayed(this::inspectReply,2000);
        });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("token",token);
        state.putBoolean("sent",sent || sending);
        if (web!=null) state.putString("resumeUrl",web.getUrl());
    }

    @Override protected void onDestroy() {
        if (web!=null) web.destroy();
        super.onDestroy();
    }
}
