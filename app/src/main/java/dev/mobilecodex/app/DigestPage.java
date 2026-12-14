package dev.mobilecodex.app;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.webkit.*;
import android.widget.*;
import org.json.JSONTokener;

public final class DigestPage extends Activity {
    private Reader reader;
    private WebView web;

    static boolean valid(String url) {
        return url != null && url.matches("https://chatgpt[.]com/space/[a-zA-Z0-9_-]+/?");
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int id = getIntent().getIntExtra("id",-1);
        String url = DigestWidget.prefs(this,id).getString("url","");
        if (id < 0 || !valid(url)) { finish(); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Button reload = new Button(this);
        reload.setText("登录后点此重新读取日报");
        box.addView(reload);
        Button external = new Button(this);
        external.setText("在外部打开原页");
        external.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))));
        box.addView(external);
        web = new WebView(this);
        box.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(box);
        reader = new Reader(web,id,url,true,() -> {});
        reload.setOnClickListener(v -> reader.start());
        reader.start();
    }

    @Override protected void onPause() {
        CookieManager.getInstance().flush();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (reader != null) reader.stop();
        if (web != null) web.destroy();
        super.onDestroy();
    }

    static final class Reader {
        final WebView web;
        final Context context;
        final int id;
        final String url;
        final boolean visible;
        final Runnable done;
        final Handler handler = new Handler(Looper.getMainLooper());
        int generation;
        Reader(WebView view,int id,String url,boolean visible,Runnable done) {
            this.web=view; this.context=view.getContext(); this.id=id;
            this.url=url; this.visible=visible; this.done=done;
            WebSettings options=view.getSettings();
            options.setAllowFileAccess(false);
            options.setAllowContentAccess(false);
            options.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            options.setJavaScriptEnabled(true);
            options.setDomStorageEnabled(true);
            options.setCacheMode(WebSettings.LOAD_NO_CACHE);
            view.setWebViewClient(new WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                    Uri u=r.getUrl();
                    if (!"https".equals(u.getScheme())) return true;
                    if (!r.isForMainFrame()) return false;
                    String host=u.getHost();
                    return !("chatgpt.com".equals(host) || (visible && ("auth.openai.com".equals(host)
                        || "auth0.openai.com".equals(host) || "accounts.google.com".equals(host)
                        || "login.live.com".equals(host) || "login.microsoftonline.com".equals(host)
                        || "appleid.apple.com".equals(host))));
                }
                @Override public void onPageFinished(WebView v,String location) {
                    if (visible && context instanceof Activity)
                        ((Activity)context).setTitle(Uri.parse(location).getHost());
                }
            });
        }
        void stop() { generation++; handler.removeCallbacksAndMessages(null); }
        void start() {
            stop();
            int token=generation;
            handler.postDelayed(() -> finish(token,null),visible?120000:35000);
            web.loadUrl(url);
            handler.postDelayed(() -> poll(token),1200);
        }
        void poll(int token) {
            if (generation!=token) return;
            String current=web.getUrl();
            if (current==null || !url.replaceAll("/$","").equals(current.split("[?#]",2)[0].replaceAll("/$",""))) {
                handler.postDelayed(() -> poll(token),1500);
                return;
            }
            String script="(()=>{if(location.origin!=='https://chatgpt.com'||location.pathname.replace(/\\/$/,'')!=='"
                +Uri.parse(url).getPath().replaceAll("/$","")
                +"')return '';return ((document.body?.innerText||'').match(/"+DigestFilter.BLOCK+"/g)||[]).slice(0,8).join('\\n')})()";
            web.evaluateJavascript(script, raw -> {
                if (generation!=token) return;
                String body=null;
                try {
                    Object text=new JSONTokener(raw).nextValue();
                    if (text instanceof String) body=DigestFilter.fromPage((String)text,System.currentTimeMillis());
                } catch (Exception ignored) {}
                if (body!=null) finish(token,body);
                else handler.postDelayed(() -> poll(token),1500);
            });
        }
        void finish(int token,String body) {
            if (token!=generation) return;
            stop();
            SharedPreferences s=DigestWidget.prefs(context,id);
            if (url.equals(s.getString("url","")) && DigestFilter.daily(s.getString("key",""))) {
                if (body!=null) {
                    s.edit().putBoolean("pageSync",true).putString("body",body).putLong("time",System.currentTimeMillis())
                        .putBoolean("page",true).putBoolean("manual",false).putBoolean("pageMiss",false).apply();
                } else s.edit().putBoolean("pageMiss",true).apply();
                DigestWidget.draw(context,id);
                if (visible) Toast.makeText(context,body==null?"未读取到今日摘要，请检查登录状态或页面日期":"今日摘要已同步到桌面",Toast.LENGTH_SHORT).show();
            }
            done.run();
        }
    }
}
