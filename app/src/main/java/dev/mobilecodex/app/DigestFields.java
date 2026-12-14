package dev.mobilecodex.app;

import java.time.*;
import java.util.*;
import java.util.regex.*;

final class DigestFields {
    static final String BLOCK = "【桌面摘要[^【】]{1,24}】[^【】]{1,12000}【完】";
    private static final Pattern HEADER = Pattern.compile("【桌面摘要\\s*(\\d{4}-\\d{2}-\\d{2})\\s*】([^【】]+)【完】");
    private static final Pattern ROW = Pattern.compile("^(?:[-*•·]\\s+)?([^：:]+)[：:](.+)$");
    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static String date(long now) {
        return Instant.ofEpochMilli(now).atZone(ZONE).toLocalDate().toString();
    }

    static Map<String,String> rows(String body) {
        Map<String,String> values = new LinkedHashMap<>();
        body = body.replaceFirst("^保研 [0-9]{2}/[0-9]{2} ", "");
        for (String line : body.split("[\\r\\n]+")) {
            Matcher m = ROW.matcher(line.trim().replace("**",""));
            if (!m.matches()) continue;
            String key = m.group(1).trim();
            String value = m.group(2).trim();
            if (key.isEmpty() || value.isEmpty()) continue;
            if (values.containsKey(key) && !values.get(key).equals(value)) value = "内容冲突，请查看原页";
            values.put(key,value);
        }
        return values;
    }

    static String extract(String text, long now) {
        Matcher m = HEADER.matcher(text);
        String result = null;
        while (m.find()) {
            if (!date(now).equals(m.group(1))) continue;
            String body = m.group(2).trim();
            if (rows(body).isEmpty() || (result != null && !result.equals(body))) return null;
            result = body;
        }
        return result;
    }

    static Map<String,String> selection(String spec) {
        Map<String,String> result = new LinkedHashMap<>();
        for (String line : spec.split("\\n")) {
            if (line.trim().isEmpty()) continue;
            String[] parts = line.split("=",2);
            String key = parts[0].trim();
            String label = parts.length == 2 ? parts[1].trim() : key;
            if (key.isEmpty() || label.isEmpty() || key.matches(".*[：:【】|｜].*") || result.containsKey(key))
                throw new IllegalArgumentException("请检查空白、重复字段或特殊符号");
            result.put(key,label);
        }
        return result;
    }

    static String display(String body, String spec) {
        Map<String,String> values = rows(body);
        Map<String,String> selected = selection(spec);
        if (selected.isEmpty()) return body.replaceFirst("^保研 [0-9]{2}/[0-9]{2} ", "");
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String,String> entry : selected.entrySet()) {
            String value = values.getOrDefault(entry.getKey(),"页面未提供");
            lines.add(entry.getValue()+"："+value);
        }
        return String.join("\n",lines);
    }

    static String template(String spec) {
        Map<String,String> selected = selection(spec);
        if (selected.isEmpty()) throw new IllegalArgumentException("请先填写字段名");
        StringBuilder text = new StringBuilder("用 $generate-daily-card 按北京时间生成当天的桌面摘要，替换日期与各字段的值。每项独占一行，保留字段名称和顺序。核查未完成写待核实。\n【桌面摘要 YYYY-MM-DD】");
        for (String key : selected.keySet()) text.append("\n").append(key).append("：待核实");
        return text.append("\n【完】").toString();
    }
}
