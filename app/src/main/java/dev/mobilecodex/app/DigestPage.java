package dev.mobilecodex.app;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.webkit.*;
import android.widget.*;
import org.json.JSONObject;
import org.json.JSONTokener;
import android.view.View;
import android.text.util.Linkify;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

public final class DigestPage extends Activity {
    private static String tr(Context context,String zh,String en) {
        return AppLanguage.locale(context).getLanguage().equals("en") ? en : zh;
    }

    private Reader reader;
    private WebView web;
    private int widgetId;
    private String pageUrl;
    private LinearLayout box;
    private Button local;
    private ScrollView scroll;
    private TextView report;
    private TextView status;

    static boolean valid(String url) {
        return url != null && url.matches("https://chatgpt[.]com/space/[a-zA-Z0-9_-]+/?");
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int id = getIntent().getIntExtra("id",-1);
        String preview = getIntent().getStringExtra("preview");
        String url = preview != null ? preview : DigestWidget.prefs(this,id).getString("url","");
        if (id < 0 || !valid(url)) { finish(); return; }
        widgetId = id;
        pageUrl = url;
        setTitle(tr(this,"每日卡片", "Daily card"));
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout actions = new LinearLayout(this);
        box.addView(actions);
        local = action(actions, tr(this,"本地全文", "Local copy"), v -> showLocal());
        action(actions, tr(this,"刷新原页", "Refresh"), v -> openPage(preview));
        action(actions, tr(this,"外部打开", "Open externally"), v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url))); }
            catch (ActivityNotFoundException e) { Toast.makeText(this,tr(this,"没有可用的浏览器", "No browser available"),Toast.LENGTH_SHORT).show(); }
        });
        status = new TextView(this);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        status.setPadding(pad,pad/2,pad,pad/2);
        box.addView(status);
        scroll = new ScrollView(this);
        report = new TextView(this);
        report.setPadding(pad,pad/2,pad,pad);
        report.setTextSize(17);
        report.setLineSpacing(0,1.25f);
        report.setAutoLinkMask(Linkify.WEB_URLS);
        report.setTextIsSelectable(true);
        scroll.addView(report);
        box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(box);
        local.setVisibility(preview == null ? View.VISIBLE : View.GONE);
        if (preview != null || !showLocal()) openPage(preview);
        else if (!DigestFilter.current(settings().getLong("reportTime",0),System.currentTimeMillis()))
            DigestPageJob.schedule(this,id);
    }

    private Button action(LinearLayout parent,String label,View.OnClickListener click) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(click);
        parent.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        return button;
    }

    private SharedPreferences settings() {
        return DigestWidget.prefs(this,widgetId);
    }

    private boolean showLocal() {
        SharedPreferences prefs = settings();
        String text = prefs.getString("reportText","");
        long saved = prefs.getLong("reportTime",0);
        boolean available = pageUrl.equals(prefs.getString("url","")) && !text.isEmpty() && saved > 0;
        local.setEnabled(available);
        if (!available) return false;
        String time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(DigestFields.ZONE).format(Instant.ofEpochMilli(saved));
        String label = DigestFilter.current(saved,System.currentTimeMillis()) ? tr(this,"本地全文", "Local copy") : tr(this,"上次全文", "Previous copy");
        status.setText(label + " · " + time + tr(this," 同步（北京时间）", " synced (Beijing time)"));
        report.setText(DigestFilter.daily(prefs.getString("key","")) ? DigestFilter.readableReport(text) : text);
        scroll.setVisibility(View.VISIBLE);
        if (web != null) web.setVisibility(View.GONE);
        return true;
    }

    private void openPage(String preview) {
        int id = widgetId;
        String url = pageUrl;
        if (web == null) {
            web = new WebView(this);
            box.addView(web,new LinearLayout.LayoutParams(-1,0,1));
            reader = new Reader(web,id,url,true,() -> {
                if (web.getVisibility() == View.VISIBLE) {
                    local.setEnabled(!settings().getString("reportText","").isEmpty());
                    status.setText(reader.problem);
                }
            });
        }
        scroll.setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        status.setText(tr(this,"正在读取原页，登录后可点刷新原页", "Loading. After signing in, tap Refresh."));
        if (preview != null) {
            reader.preview = body -> {
                if (body != null) setResult(RESULT_OK,new Intent().putExtra("body",body).putExtra("url",url));
                else Toast.makeText(this,reader.problem,Toast.LENGTH_LONG).show();
                finish();
            };
        }
        reader.start();
    }

    private final SharedPreferences.OnSharedPreferenceChangeListener onUpdate = (prefs,key) -> {
        if ("reportTime".equals(key) && scroll.getVisibility() == View.VISIBLE) showLocal();
    };

    @Override protected void onStart() {
        super.onStart();
        if (scroll != null) {
            settings().registerOnSharedPreferenceChangeListener(onUpdate);
            if (scroll.getVisibility() == View.VISIBLE) showLocal();
        }
    }

    @Override protected void onStop() {
        if (scroll != null) settings().unregisterOnSharedPreferenceChangeListener(onUpdate);
        super.onStop();
    }

    @Override protected void onPause() {
        if (web != null) CookieManager.getInstance().flush();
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
        String problem;
        boolean custom, admissions;
        String candidate;
        String fullText;
        long started;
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
            candidate = null;
            fullText = null;
            started = System.currentTimeMillis();
            problem = tr(context,"无法读取，请检查网络或登录状态", "Check your connection and sign-in status");
            SharedPreferences settings = DigestWidget.prefs(context,id);
            custom = preview != null || settings.getBoolean("custom",false);
            admissions = DigestFilter.daily(settings.getString("key","")) && url.equals(settings.getString("url",""));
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
            if (custom && admissions) pattern += "|" + DigestFilter.BLOCK;
            String script = """
                (() => {
                  if (location.origin !== 'https://chatgpt.com' || location.pathname.replace(/\\/$/, '') !== '%PATH%') return null;
                  const pattern = /%PATTERN%/g;
                  const text = document.body?.innerText || '';
                  const blocks = (text.match(pattern) || []).slice(0, 8);
                  if (!blocks.length) return null;
                  const result = {source: blocks.join('\\n')};
                  if (document.readyState !== 'complete') return result;
                  const roots = document.querySelectorAll('main,[role="main"],article,.ProseMirror,[contenteditable="true"],[role="document"]');
                  const root = [...roots].find(el => el.getClientRects().length &&
                    el.innerText.includes(blocks[0]) && el.innerText.replace(pattern, '').trim() &&
                    !el.querySelector('aside,nav,[role="navigation"]'));
                  if (!root || root.closest('[aria-busy="true"]') || root.querySelector('[aria-busy="true"]')) return result;
                  const rendered = root.innerText.trim();
                  const links = new Map();
                  for (const link of root.querySelectorAll('a[href]')) {
                    if (!link.getClientRects().length || !['http:', 'https:'].includes(link.protocol)) continue;
                    if (!rendered.includes(link.href)) links.set(link.href,link.innerText.trim());
                  }
                  let article = rendered;
                  if (links.size) {
                    article += '\\n\\n原文链接';
                    for (const [href, label] of links) article += '\\n' + label + ' ' + href;
                  }
                  if (article.length <= 250000) result.report = article;
                  return result;
                })()
                """.replace("%PATH%",Uri.parse(url).getPath().replaceAll("/$",""))
                    .replace("%PATTERN%",pattern);
            web.evaluateJavascript(script, raw -> {
                if (generation!=token) return;
                String body=null;
                try {
                    Object text=new JSONTokener(raw).nextValue();
                    if (text instanceof JSONObject page) {
                        String source = page.getString("source");
                        long now = System.currentTimeMillis();
                        body = DigestFilter.summary(source,now,custom,admissions);
                        if (body != null && preview == null) {
                            String article = page.optString("report","");
                            if (!article.isEmpty() && article.equals(candidate)) {
                                fullText = article;
                            } else if (now - started < 28000) {
                                candidate = article;
                                handler.postDelayed(() -> poll(token),1500);
                                return;
                            }
                        }
                        problem = source.contains(DigestFields.date(now))
                            ? tr(context,"摘要格式异常，请检查字段和结束标记", "Check the summary format and end marker") : tr(context,"今日摘要尚未更新", "Today's summary is not ready");
                        if (body == null && (!visible || preview != null)) { finish(token,null); return; }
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
            if (url.equals(s.getString("url","")) && s.getLong("lastReadStarted",0) <= started
                    && (visible || !s.getBoolean("manual",false)) && DigestWidget.usesPage(s) && custom == s.getBoolean("custom",false)) {
                if (custom && body != null && s.getBoolean("strict",false)
                        && !DigestFields.matchesConfig(body,s.getString("fields",""),s.getString("limits",""))) {
                    problem = tr(context,"页面字段或正文与配置不符，请检查字段和顺序", "Check the keywords, order and character limits");
                    body = null;
                }
                if (body!=null) {
                    long now = System.currentTimeMillis();
                    SharedPreferences.Editor edit = s.edit().remove("problem").putBoolean("pageSync",true)
                        .putString("body",body).putLong("time",now).putLong("lastReadStarted",started)
                        .putBoolean("page",true).putBoolean("manual",false).putBoolean("pageMiss",false);
                    problem = tr(context,"摘要已同步，未能提取完整正文", "Summary updated. Full text unavailable.");
                    if (fullText != null) {
                        edit.putString("reportText",fullText).putLong("reportTime",now);
                        problem = tr(context,"已同步摘要和本地全文", "Summary and local copy updated");
                    }
                    edit.apply();
                } else s.edit().putString("problem",problem).putBoolean("pageMiss",true).apply();
                DigestWidget.draw(context,id);
                if (visible) Toast.makeText(context,problem,Toast.LENGTH_SHORT).show();
            }
            done.run();
        }
    }
}
