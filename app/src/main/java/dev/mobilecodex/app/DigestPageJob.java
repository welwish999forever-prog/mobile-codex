package dev.mobilecodex.app;

import android.app.job.*;
import android.content.*;
import android.webkit.WebView;
import java.util.HashMap;

public final class DigestPageJob extends JobService {
    private static int jobId(int id) { return 0x34000000 | (id & 0xffffff); }
    private final HashMap<Integer,DigestPage.Reader> active = new HashMap<>();

    static void schedule(Context c,int id) {
        SharedPreferences s=DigestWidget.prefs(c,id);
        if (!s.getBoolean("pageSync",false) || !DigestFilter.daily(s.getString("key","")) || !DigestPage.valid(s.getString("url",""))) return;
        long now=System.currentTimeMillis();
        if (DigestFilter.current(s.getLong("time",0),now) && s.getBoolean("page",false)) return;
        if (java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.of("Asia/Shanghai")).getHour()<8) return;
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if (scheduler.getPendingJob(jobId(id))!=null) return;
        android.os.PersistableBundle data=new android.os.PersistableBundle();
        data.putInt("widget",id);
        scheduler.schedule(new JobInfo.Builder(jobId(id),new ComponentName(c,DigestPageJob.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(data).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        int id=params.getExtras().getInt("widget",-1);
        SharedPreferences s=DigestWidget.prefs(this,id);
        String url=s.getString("url","");
        if (!s.getBoolean("pageSync",false) || id<0 || !DigestPage.valid(url) || !DigestFilter.daily(s.getString("key",""))) return false;
        try {
            WebView web=new WebView(this);
            web.layout(0,0,1080,1920);
            DigestPage.Reader reader=new DigestPage.Reader(web,id,url,false,() -> {
                cleanup(id);
                jobFinished(params,false);
            });
            active.put(id,reader);
            reader.start();
            return true;
        } catch (RuntimeException unavailable) {
            cleanup(id);
            s.edit().putBoolean("pageMiss",true).apply();
            DigestWidget.draw(this,id);
            return false;
        }
    }
    private void cleanup(int id) {
        DigestPage.Reader reader=active.remove(id);
        if (reader!=null) { reader.stop(); reader.web.destroy(); }
    }
    @Override public boolean onStopJob(JobParameters params) {
        cleanup(params.getExtras().getInt("widget",-1));
        return false;
    }
}
