package dev.mobilecodex.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.*;
import android.widget.*;
import java.util.List;
import android.content.Intent;
import org.json.JSONTokener;

public final class DigestTask extends Activity {
    private boolean english() { return AppLanguage.locale(this).getLanguage().equals("en"); }
    private String tr(String zh,String en) { return english() ? en : zh; }

    private WebView web;
    private TextView status;
    private boolean choosing;

    @Override protected void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_Material_Light);
        super.onCreate(state);
        String lookup=getIntent().getStringExtra("lookup");
        if (!DigestBinding.taskLink(lookup)) { finish(); return; }
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        status=new TextView(this);
        status.setPadding(24,12,24,12);
        status.setText(tr("打开任务详情后，点读取页面链接","Open task details, then read links"));
        box.addView(status);
        Button submit=new Button(this);
        submit.setText(tr("读取页面链接","Read page links"));
        submit.setOnClickListener(v -> findPage(false));
        box.addView(submit);
        web=new WebView(this);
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
                if (lookup.equals(url)) view.postDelayed(() -> findPage(true),1800);
            }
        });
        web.loadUrl(lookup);
    }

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

    @Override protected void onDestroy() {
        if (web!=null) {
            ((android.view.ViewGroup)web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}

