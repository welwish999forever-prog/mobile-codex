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
        String preview = getIntent().getStringExtra("preview");
        String url = preview != null ? preview : DigestWidget.prefs(this,id).getString("url","");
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
        if (preview != null) {
            reader.preview = body -> {
                if (body != null) setResult(RESULT_OK,new Intent().putExtra("body",body).putExtra("url",url));
                else Toast.makeText(this,reader.problem,Toast.LENGTH_LONG).show();
                finish();
            };
        }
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
        java.util.function.Consumer<String> preview;
        String problem = "无法读取，请检查网络或登录状态";
        boolean custom;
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
            custom = preview != null || DigestWidget.prefs(context,id).getBoolean("custom",false);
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
            String pattern = custom ? DigestFields.BLOCK : DigestFilter.BLOCK;
            String script="(()=>{if(location.origin!=='https://chatgpt.com'||location.pathname.replace(/\\/$/,'')!=='"
                +Uri.parse(url).getPath().replaceAll("/$","")
                +"')return '';const t=document.body?.innerText||'';return (t.match(/"+pattern+"/g)||[]).slice(0,8).join('\\n') || (t.includes('【桌面摘要')||t.includes('【保研日报')?'INVALID':'')})()";
            web.evaluateJavascript(script, raw -> {
                if (generation!=token) return;
                String body=null;
                try {
                    Object text=new JSONTokener(raw).nextValue();
                    if (text instanceof String source && !source.isEmpty()) {
                        long now = System.currentTimeMillis();
                        body = custom ? DigestFields.extract(source,now) : DigestFilter.fromPage(source,now);
                        problem = source.equals("INVALID") || source.contains(DigestFields.date(now))
                            ? "摘要格式异常，请检查字段和结束标记" : "今日摘要尚未更新";
                        if (body == null && (!visible || (preview != null && !source.equals("INVALID")))) { finish(token,null); return; }
                    }
                } catch (Exception ignored) {}
                if (body!=null) finish(token,body);
                else handler.postDelayed(() -> poll(token),1500);
            });
        }
        void finish(int token,String body) {
            if (token!=generation) return;
            stop();
            if (preview != null) { preview.accept(body); return; }
            SharedPreferences s=DigestWidget.prefs(context,id);
            if (url.equals(s.getString("url","")) && DigestWidget.usesPage(s) && custom == s.getBoolean("custom",false)) {
                if (custom && body != null && s.getBoolean("strict",false)
                        && !DigestFields.matchesConfig(body,s.getString("fields",""))) {
                    problem = "页面字段或正文与配置不符，请检查字段和顺序";
                    body = null;
                }
                if (body!=null) {
                    s.edit().remove("problem").putBoolean("pageSync",true).putString("body",body).putLong("time",System.currentTimeMillis())
                        .putBoolean("page",true).putBoolean("manual",false).putBoolean("pageMiss",false).apply();
                } else s.edit().putString("problem",problem).putBoolean("pageMiss",true).apply();
                DigestWidget.draw(context,id);
                if (visible) Toast.makeText(context,body==null?problem:"今日摘要已同步到桌面",Toast.LENGTH_SHORT).show();
            }
            done.run();
        }
    }
}
