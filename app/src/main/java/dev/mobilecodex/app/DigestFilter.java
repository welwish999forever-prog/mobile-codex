package dev.mobilecodex.app;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class DigestFilter {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MM/dd", Locale.ROOT)
        .withZone(ZoneId.of("Asia/Shanghai"));
    private static final Pattern DAILY = Pattern.compile(
        "^(?:每日保研情报[：: ]+)?保研\\s*([0-9]{2}/[0-9]{2})\\s*政策[：:]\\s*([^\\r\\n]{1,70}?)\\s*任务[：:]\\s*([^\\r\\n]{1,70})$");

    static final String BLOCK = "【保研日报[^【】]{1,24}】[^【】]{1,160}【完】";
    private static final ZoneId CN = ZoneId.of("Asia/Shanghai");
    private static final Pattern PAGE = Pattern.compile(
        "【保研日报\\s*([0-9]{4}-[0-9]{2}-[0-9]{2})\\s*】\\s*政策[：:]\\s*([^｜|【】]{1,48})[｜|]\\s*任务[：:]\\s*([^｜|【】]{1,48})【完】");

    static boolean current(long time, long now) {
        return time > 0 && Instant.ofEpochMilli(time).atZone(CN).toLocalDate()
            .equals(Instant.ofEpochMilli(now).atZone(CN).toLocalDate());
    }

    static String fromPage(String text, long now) {
        String date = Instant.ofEpochMilli(now).atZone(CN).toLocalDate().toString();
        Matcher m = PAGE.matcher(text.replaceAll("\\s+", " "));
        String result = null;
        while (m.find()) {
            if (!date.equals(m.group(1))) continue;
            String body = "保研 " + DATE.format(Instant.ofEpochMilli(now)) + " 政策：" + m.group(2).trim()
                + "\n任务：" + m.group(3).trim();
            if (result != null && !result.equals(body)) return null;
            result = match("保研", "", body, now);
        }
        return result;
    }

    static String summary(String source, long now, boolean custom, boolean admissions) {
        if (!custom) return fromPage(source,now);
        String current = DigestFields.extract(source,now);
        if (current != null || !admissions || source.contains("【桌面摘要 " + DigestFields.date(now))) return current;
        String legacy = fromPage(source,now);
        return legacy == null ? null : stripDate(legacy);
    }

    static String stripDate(String body) {
        return body.replaceFirst("^保研 [0-9]{2}/[0-9]{2} ", "");
    }

    static String readableReport(String text) {
        return PAGE.matcher(text).replaceAll("保研日报 $1\n政策：$2\n任务：$3");
    }

    static boolean daily(String key) {
        return "保研".equals(key) || "每日保研情报".equals(key);
    }

    static String match(String key, String title, String body, long now) {
        if (key.isEmpty()) return null;
        if (!daily(key)) return (title + " " + body).contains(key)
            ? (body.trim().isEmpty() ? title : body) : null;
        Matcher m = DAILY.matcher(body.trim());
        if (!m.matches() || !DATE.format(Instant.ofEpochMilli(now)).equals(m.group(1))) return null;
        String policy = m.group(2).trim(), task = m.group(3).trim();
        if (policy.isEmpty() || task.isEmpty()) return null;
        return "保研 " + m.group(1) + " 政策：" + policy + "\n任务：" + task;
    }
}
