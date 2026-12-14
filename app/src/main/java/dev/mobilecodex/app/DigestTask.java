package dev.mobilecodex.app;

import android.app.Activity;
import android.app.AlertDialog;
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
        if (getIntent().getStringExtra("lookup")==null)
            setTheme(android.R.style.Theme_Material_Light_Dialog_Alert);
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
        if (lookup==null) {
            setTitle(getIntent().getStringExtra("title"));
            setFinishOnTouchOutside(false);
        }
        status.setText(lookup!=null ? tr("打开任务详情后，点读取页面链接", "Open task details, then read links")
            : sent ? waiting() : tr("正在检查 ChatGPT 登录状态…","Checking ChatGPT sign-in…"));
        box.addView(status);
        submit = new Button(this);
        submit.setText(lookup!=null ? tr("读取页面链接","Read page links") : tr("重试","Retry"));
        submit.setVisibility(lookup!=null ? android.view.View.VISIBLE : android.view.View.GONE);
        submit.setOnClickListener(v -> {
            if (lookup!=null) { findPage(false); return; }
            submit.setVisibility(android.view.View.GONE);
            attempts=0;
            if (sent) { checks=0; inspectReply(); }
            else { web.reload(); web.postDelayed(this::autoSend,1200); }
        });
        box.addView(submit);
        web = new WebView(this);
        box.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(box);
        if (lookup==null) showLogin(false);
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
                if (lookup!=null) setTitle(Uri.parse(url).getHost());
                if (lookup!=null && lookup.equals(url)) view.postDelayed(() -> findPage(true),1800);
            }
        });
        web.loadUrl(lookup!=null ? lookup : sent && DigestBinding.taskLink(resumeUrl) ? resumeUrl : "https://chatgpt.com/");
        if (lookup==null) {
            if (sent) web.postDelayed(this::inspectReply,2000);
            else web.postDelayed(this::autoSend,1000);
        }
    }

    private boolean loginVisible;
    private void showLogin(boolean visible) {
        loginVisible=visible;
        int width=getResources().getDisplayMetrics().widthPixels;
        getWindow().setLayout(visible ? -1 : (int)(width*0.9),visible ? -1 : -2);
        web.setImportantForAccessibility(visible ? android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO : android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        web.setVisibility(visible ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
        web.setLayoutParams(new LinearLayout.LayoutParams(-1,visible ? 0 : 1,visible ? 1 : 0));
    }

    private String waiting() {
        return tr("等待 ChatGPT 确认任务和下次运行时间…","Waiting for ChatGPT to confirm the task and its next run…");
    }

    private boolean closed() { return isFinishing() || isDestroyed(); }

    private void retry(String detail) {
        sending=false;
        status.setText(detail);
        submit.setVisibility(android.view.View.VISIBLE);
    }

    private void autoSend() {
        if (sent || sending || closed()) return;
        // Return only a classification to Android. Session data stays inside the same-origin page.
        web.evaluateJavascript("""
            (() => {
              if (location.origin!=='https://chatgpt.com') return ['auth.openai.com','auth0.openai.com','accounts.google.com','login.live.com','login.microsoftonline.com','appleid.apple.com'].includes(location.hostname) ? 'login' : 'loading';
              if (location.pathname.startsWith('/auth/')) return 'login';
              if (!window.__welwishSessionPending && !window.__welwishSession) {
                window.__welwishSessionPending=true;
                fetch('/api/auth/session',{credentials:'same-origin',cache:'no-store'})
                  .then(async r=>{
                    if (r.status===401) return 'login';
                    if (!r.ok) return '';
                    const session=await r.json();
                    if (session?.user?.id || session?.user?.email) return 'ready';
                    return document.querySelector('[data-testid="login-button"]') ? 'login' : '';
                  }).then(s=>{window.__welwishSession=s;}).catch(()=>{})
                  .finally(()=>{window.__welwishSessionPending=false;});
              }
              const session=window.__welwishSession;
              if (session==='login') window.__welwishSession='';
              if (session) return session;
              if (document.querySelector('[data-testid="profile-button"],[data-testid="accounts-profile-button"]')) return 'ready';
              return document.querySelector('[data-testid="login-button"]') ? 'login' : 'loading';
            })()
            """,raw -> {
                if (closed() || sent || sending) return;
                String phase=decode(raw);
                if ("login".equals(phase)) {
                    attempts=0;
                    if (!loginVisible) showLogin(true);
                    status.setText(tr("请登录 ChatGPT，完成后将自动继续","Sign in to ChatGPT to continue automatically"));
                } else if ("ready".equals(phase)) {
                    showLogin(false);
                    if (web.getUrl()==null || !"/".equals(Uri.parse(web.getUrl()).getPath())) {
                        web.loadUrl("https://chatgpt.com/");
                        web.postDelayed(this::autoSend,1200);
                        return;
                    }
                    status.setText(tr("已登录","Signed in"));
                    sending=true;
                    web.postDelayed(this::send,500);
                    return;
                } else if (++attempts>60) {
                    retry(tr("暂时无法确认登录状态，请检查网络后重试。","Could not check sign-in. Check your connection and retry."));
                    return;
                }
                web.postDelayed(this::autoSend,1200);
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

    private static final String COMPOSER = """
        const box=[...document.querySelectorAll('#prompt-textarea,main [contenteditable="true"],form textarea')]
          .find(el=>(el.isContentEditable || el.tagName==='TEXTAREA') && el.getClientRects().length);
        const valueOf=()=>box?.tagName==='TEXTAREA' ? box.value : box?.innerText;
        const compact=s=>(s||'').replace(/\\s+/g,' ').trim();
        """;

    private int submitChecks;
    private boolean clickPossible;
    private void send() {
        if (closed() || sent) return;
        status.setText(tr("已登录 · 正在提交…","Signed in · Submitting…"));
        submitChecks=0;
        submitWhenReady();
    }

    private void submitWhenReady() {
        if (closed() || sent) return;
        boolean allowClick=submitChecks>0;
        clickPossible=allowClick;
        String script="((value,allowClick)=>{" + COMPOSER + """
            if (location.origin!=='https://chatgpt.com' || location.pathname!=='/' ||
                document.querySelector('[data-message-author-role]')) return 'wrongChat';
            if (!box) return 'pending';
            if (!compact(valueOf())) {
              box.focus();
              if (box.tagName==='TEXTAREA') {
                Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set.call(box,value);
              } else {
                document.execCommand('insertText',false,value);
                if (!compact(valueOf())) box.textContent=value;
              }
              box.dispatchEvent(new InputEvent('input',{bubbles:true,inputType:'insertText',data:value}));
              return 'pending';
            }
            if (compact(valueOf())!==compact(value)) return 'draft';
            if (!allowClick) return 'pending';
            const button=document.querySelector('button[data-testid="send-button"],button#composer-submit-button[aria-label*="Send" i],button#composer-submit-button[aria-label*="发送"]');
            if (!button || button.disabled || button.getAttribute('aria-disabled')==='true' ||
                !button.getClientRects().length || button.querySelector('[data-testid="voice-mode-button"]')) return 'pending';
            button.click();
            return 'clicked';
        })""";
        web.evaluateJavascript(script+"("+JSONObject.quote(prompt)+","+allowClick+")",raw -> {
            clickPossible=false;
            if (closed()) return;
            String result=decode(raw);
            if ("clicked".equals(result)) {
                sent=true;
                status.setText(waiting());
                web.postDelayed(this::inspectReply,1000);
            } else if ("pending".equals(result) && ++submitChecks<40) {
                web.postDelayed(this::submitWhenReady,500);
            } else {
                retry(tr("未发送。无法在空白对话中提交指令，请重试。","Request not sent. Could not submit in an empty chat. Retry."));
            }
        });
    }

    private int checks;
    private void inspectReply() {
        if (closed()) return;
        if (++checks>120) {
            retry(tr("尚未收到确认。重试仅检查回执，也可返回绑定已有任务。","No confirmation yet. Retry checks the receipt only, or go back to link an existing task."));
            return;
        }
        String script = """
            ((token) => {
              if (['auth.openai.com','auth0.openai.com','accounts.google.com','login.live.com','login.microsoftonline.com','appleid.apple.com'].includes(location.hostname)) return '__LOGIN__';
              if (location.origin !== 'https://chatgpt.com') return '';
              if (location.pathname.startsWith('/auth/') || document.querySelector('[data-testid="login-button"]')) return '__LOGIN__';
              if (document.querySelector('[data-testid="stop-button"]')) return '';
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
            if ("__LOGIN__".equals(reply)) {
                if (!loginVisible) {
                    if (DigestBinding.taskLink(web.getUrl())) resumeUrl=web.getUrl();
                    showLogin(true);
                }
                checks=0;
                status.setText(tr("请重新登录以继续检查回执","Sign in again to continue checking the receipt"));
                web.postDelayed(this::inspectReply,1500);
                return;
            }
            if (loginVisible && web.getUrl()!=null && !web.getUrl().startsWith("https://chatgpt.com/auth/") && web.getUrl().startsWith("https://chatgpt.com/")) {
                showLogin(false);
                status.setText(waiting());
                if (DigestBinding.taskLink(resumeUrl) && !DigestBinding.taskLink(web.getUrl())) web.loadUrl(resumeUrl);
            }
            if (DigestBinding.taskLink(web.getUrl())) resumeUrl=web.getUrl();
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
        state.putBoolean("sent",sent || clickPossible);
        if (web!=null) state.putString("resumeUrl",DigestBinding.taskLink(web.getUrl()) ? web.getUrl() : resumeUrl);
    }

    @Override protected void onDestroy() {
        if (web!=null) {
            ((android.view.ViewGroup)web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}

