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
