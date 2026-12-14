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
    private Button submit, copy, openChatButton;
    private TextView manualStatus;
    private boolean manualMode;
    private String pageError;
    private FrameLayout overlay;
    private String prompt;
    private boolean sent;

    private String lookup, token, link;
    private int attempts;
    private boolean sending;
    private String resumeUrl;

    @Override protected void onCreate(Bundle state) {
        if (getIntent().getStringExtra("lookup")!=null)
            setTheme(android.R.style.Theme_Material_Light);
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
            copy.setVisibility(android.view.View.GONE);
            openChatButton.setVisibility(android.view.View.GONE);
            attempts=0;
            if (sent) { checks=0; inspectReply(); }
            else { web.reload(); web.postDelayed(this::autoSend,1200); }
        });
        box.addView(submit);
        if (lookup==null) {
            copy=new Button(this);
            copy.setText(tr("复制创建指令","Copy creation request"));
            copy.setVisibility(android.view.View.GONE);
            copy.setOnClickListener(v -> {
                copyRequest();
                status.setText(tr("已复制。可粘贴到 ChatGPT 空白对话，创建后在卡片中绑定已有任务。","Copied. Paste into a new ChatGPT chat, then link the existing task to the card."));
            });
            box.addView(copy);
            openChatButton=new Button(this);
            openChatButton.setText(tr("打开网页并手动发送","Open chat to send manually"));
            openChatButton.setVisibility(android.view.View.GONE);
            openChatButton.setOnClickListener(v -> openManualChat());
            box.addView(openChatButton);
        }
        web = new WebView(this);
        if (lookup!=null) {
            box.addView(web,new LinearLayout.LayoutParams(-1,0,1));
            setContentView(box);
        } else {
            FrameLayout root=new FrameLayout(this);
            LinearLayout browser=new LinearLayout(this);
            browser.setOrientation(LinearLayout.VERTICAL);
            manualStatus=new TextView(this);
            manualStatus.setPadding(24,16,24,16);
            manualStatus.setText(tr("创建指令已复制。请在空白对话中粘贴并发送一次。","Request copied. Paste it into an empty chat and send once."));
            manualStatus.setVisibility(android.view.View.GONE);
            browser.addView(manualStatus);
            browser.addView(web,new LinearLayout.LayoutParams(-1,0,1));
            root.addView(browser,new FrameLayout.LayoutParams(-1,-1));
            overlay=new FrameLayout(this);
            overlay.setBackgroundColor(0x66000000);
            overlay.setClickable(true);
            overlay.setFocusableInTouchMode(true);
            root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
            LinearLayout panel=box;
            panel.setBackgroundColor(0xfffafafa);
            int pad=(int)(16*getResources().getDisplayMetrics().density);
            panel.setPadding(pad,pad,pad,pad);
            TextView name=new TextView(this);
            name.setText(getIntent().getStringExtra("title"));
            name.setTextColor(0xff161616);
            name.setTextSize(20);
            status.setTextColor(0xff333333);
            panel.addView(name,0);
            FrameLayout.LayoutParams progress=new FrameLayout.LayoutParams(-1,-2,android.view.Gravity.CENTER);
            progress.setMargins(pad,pad,pad,pad);
            overlay.addView(panel,progress);
            setContentView(root);
            showLogin(false);
        }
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
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap icon) {
                pageError=null;
            }
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error) {
                if (request.isForMainFrame()) pageError=tr("ChatGPT 网页加载失败。","The ChatGPT page failed to load.");
            }
            @Override public void onReceivedHttpError(WebView view,WebResourceRequest request,WebResourceResponse response) {
                if (request.isForMainFrame()) pageError="ChatGPT HTTP "+response.getStatusCode();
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
        overlay.setVisibility(visible ? android.view.View.GONE : android.view.View.VISIBLE);
        web.setImportantForAccessibility(visible ? android.view.View.IMPORTANT_FOR_ACCESSIBILITY_AUTO : android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        // Keep Chromium's layout viewport at phone size while the status panel covers the page.
        web.setAlpha(visible ? 1f : 0.01f);
        if (visible) {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            web.requestFocus();
        } else {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            overlay.requestFocus();
        }
    }

    private String waiting() {
        return tr("等待 ChatGPT 确认任务和下次运行时间…","Waiting for ChatGPT to confirm the task and its next run…");
    }

    private boolean closed() { return isFinishing() || isDestroyed(); }

    private void retry(String detail) {
        sending=false;
        status.setText(detail);
        submit.setVisibility(android.view.View.VISIBLE);
        if (copy!=null && !sent) {
            copy.setVisibility(android.view.View.VISIBLE);
            openChatButton.setVisibility(android.view.View.VISIBLE);
        }
    }

    private void copyRequest() {
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
            android.content.ClipData.newPlainText(tr("创建定时任务","Create schedule"),prompt));
    }

    private void openManualChat() {
        if (closed() || sent || sending) return;
        manualMode=true;
        copyRequest();
        manualStatus.setVisibility(android.view.View.VISIBLE);
        showLogin(true);
        if (pageError!=null || !"https://chatgpt.com/".equals(web.getUrl())) web.loadUrl("https://chatgpt.com/");
        checks=0;
        inspectReply();
    }

    private void autoSend() {
        if (sent || sending || manualMode || closed()) return;
        // Return only a classification to Android. Session data stays inside the same-origin page.
        web.evaluateJavascript("""
            (() => {
              if (location.origin!=='https://chatgpt.com') return ['auth.openai.com','auth0.openai.com','accounts.google.com','login.live.com','login.microsoftonline.com','appleid.apple.com'].includes(location.hostname) ? 'login' : 'loading';
              if (location.pathname.startsWith('/auth/') || document.querySelector('[data-testid="login-button"]')) return 'login';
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
                } else if (pageError!=null) {
                    retry(pageError);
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
        const selectors=['#prompt-textarea','[data-testid="composer-text-input"]',
          'form [contenteditable]:not([contenteditable="false"])','main [contenteditable]:not([contenteditable="false"])',
          'form textarea','main textarea[placeholder]'];
        const box=selectors.flatMap(selector=>[...document.querySelectorAll(selector)])
          .find(el=>(el.isContentEditable || el.tagName==='TEXTAREA') &&
            !el.disabled && !el.readOnly && el.getClientRects().length &&
            getComputedStyle(el).visibility==='visible');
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
            if (document.querySelector('form#challenge-form,#challenge-stage')) return 'challenge';
            if (document.querySelector('[data-testid="login-button"]')) return 'needsLogin';
            if (!box) return document.readyState==='complete' ? 'noEditor' : 'loadingPage';
            if (!compact(valueOf())) {
              box.focus();
              if (box.tagName==='TEXTAREA') {
                Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set.call(box,value);
              } else {
                // Rich-text editors can maintain their own document model.
                try {
                  const data=new DataTransfer();
                  data.setData('text/plain',value);
                  box.dispatchEvent(new ClipboardEvent('paste',{bubbles:true,cancelable:true,clipboardData:data}));
                } catch (_) {}
                if (!compact(valueOf())) document.execCommand('insertText',false,value);
                if (!compact(valueOf())) box.textContent=value;
              }
              box.dispatchEvent(new InputEvent('input',{bubbles:true,inputType:'insertText',data:value}));
              return 'filling';
            }
            if (compact(valueOf())!==compact(value)) return 'draft';
            if (!allowClick) return 'pending';
            const button=[...document.querySelectorAll('button[data-testid="send-button"],button#composer-submit-button[aria-label*="Send" i],button#composer-submit-button[aria-label*="发送"],form button[type="submit"][aria-label*="Send" i],form button[type="submit"][aria-label*="发送"]')].find(b=>b.getClientRects().length);
            if (!button) return 'noButton';
            if (button.disabled || button.getAttribute('aria-disabled')==='true' ||
                !button.getClientRects().length || button.querySelector('[data-testid="voice-mode-button"]')) return 'disabled';
            button.click();
            return 'clicked';
        })""";
        web.evaluateJavascript(script+"("+JSONObject.quote(prompt)+","+allowClick+")",raw -> {
            clickPossible=false;
            if (closed()) return;
            String result=decode(raw);
            if ("needsLogin".equals(result)) {
                sending=false;
                showLogin(true);
                web.postDelayed(this::autoSend,1200);
            } else if ("clicked".equals(result)) {
                sent=true;
                status.setText(waiting());
                web.postDelayed(this::inspectReply,1000);
            } else if (java.util.Arrays.asList("pending","noEditor","loadingPage","filling","noButton","disabled").contains(result) && pageError==null && ++submitChecks<60) {
                web.postDelayed(this::submitWhenReady,500);
            } else {
                String detail=switch (result) {
                    case "wrongChat" -> tr("当前页面不是空白对话。","The page is not an empty chat.");
                    case "draft" -> tr("输入框内容与本次指令不同，已保留草稿。","The editor contains a different draft. It was preserved.");
                    case "challenge" -> tr("ChatGPT 网页要求完成验证。","ChatGPT requires a browser check.");
                    case "loadingPage" -> tr("ChatGPT 网页加载超时。","The ChatGPT page did not finish loading.");
                    case "noEditor" -> tr("页面未出现可用的输入框。","The chat editor did not appear.");
                    case "noButton" -> tr("指令已填入，但找不到发送按钮。","The request is filled in, but the Send button was not found.");
                    case "disabled" -> tr("指令已填入，但发送按钮尚不可用。","The request is filled in, but Send is disabled.");
                    case "filling" -> tr("网页输入框未保留指令。","The editor did not retain the request.");
                    default -> tr("无法读取网页控件状态。","Could not read the chat controls.");
                };
                retry(tr("未发送。","Request not sent. ")+(pageError==null ? detail : pageError));
            }
        });
    }

    private int checks;
    private void inspectReply() {
        if (closed()) return;
        if (++checks>120) {
            if (manualMode) {
                manualStatus.setText(tr("尚未收到可绑定的回执。可返回卡片并绑定已有任务。","No matching receipt yet. You can go back and link the existing task."));
                return;
            }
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
            if (!manualMode && loginVisible && web.getUrl()!=null && !web.getUrl().startsWith("https://chatgpt.com/auth/") && web.getUrl().startsWith("https://chatgpt.com/")) {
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
        state.putBoolean("sent",sent || clickPossible || manualMode);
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

