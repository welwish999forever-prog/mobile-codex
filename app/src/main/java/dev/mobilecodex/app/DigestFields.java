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
            if (key.isEmpty() || label.isEmpty() || key.matches("(?s).*[：:【】|｜\\r\\x0B\\f\\x1C-\\x1E\\x85\\u2028\\u2029].*") || result.containsKey(key))
                throw new IllegalArgumentException("请检查空白、重复字段或特殊符号");
            result.put(key,label);
        }
        return result;
    }

    static boolean matchesConfig(String body, String spec) {
        return matchesConfig(body,spec,"");
    }

    static int[] limits(String saved,int size) {
        int[] result = new int[size];
        Arrays.fill(result,70);
        if (saved == null || saved.isEmpty()) return result;
        String[] parts = saved.split(",");
        for (int i=0;i<Math.min(size,parts.length);i++) {
            if (parts[i].matches("[1-9]|[1-6][0-9]|70")) result[i]=Integer.parseInt(parts[i]);
        }
        return result;
    }

    static boolean matchesConfig(String body, String spec, String saved) {
        List<String> keys = new ArrayList<>(selection(spec).keySet());
        int[] caps = limits(saved,keys.size());
        String[] lines = body.split("\\r?\\n", -1);
        if (lines.length != keys.size()) return false;
        for (int i = 0; i < lines.length; i++) {
            int colon = lines[i].indexOf('：');
            if (colon < 1 || !lines[i].substring(0, colon).equals(keys.get(i))) return false;
            String value = lines[i].substring(colon + 1).trim();
            if (value.isEmpty() || (value.codePointCount(0, value.length()) > caps[i] && !value.equals("待核实"))
                    || value.matches("(?s).*[|｜【】\\r\\x0B\\f\\x1C-\\x1E\\x85\\u2028\\u2029].*")
                    || value.contains("://") || WEB_LINK.matcher(value).find()) return false;
        }
        return true;
    }

    private static final Pattern WEB_LINK = Pattern.compile(
        "(?i)(?<![a-z0-9_.-])(?:www\\.[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,}"
        + "|(?:[a-z0-9-]+\\.)+(?:com|net|org|edu|gov|ac|cn|uk|jp|de|eu|io|ai|co|info|me|dev|app|xyz))"
        + "(?![a-z0-9_-]|\\.[a-z0-9])");

    static String display(String body, String spec) {
        return display(body,spec,"",false);
    }

    static String display(String body,String spec,String saved,boolean english) {
        Map<String,String> values = rows(body);
        Map<String,String> selected = selection(spec);
        if (selected.isEmpty()) return body.replaceFirst("^保研 [0-9]{2}/[0-9]{2} ", "");
        List<String> lines = new ArrayList<>();
        int[] caps = limits(saved,selected.size());
        int index=0;
        for (Map.Entry<String,String> entry : selected.entrySet()) {
            String value = values.get(entry.getKey());
            int cap = caps[index++];
            if (value == null) value = body.isEmpty() ? "…" : (english ? "Missing" : "页面未提供");
            else if (!value.equals("待核实") && value.codePointCount(0,value.length())>cap)
                value = value.substring(0,value.offsetByCodePoints(0,cap));
            lines.add(entry.getValue()+"："+value);
        }
        return String.join("\n",lines);
    }

    static String taskPrompt(String title, String url, String spec, boolean custom, String schedule, String instructions) {
        return taskPrompt(title,url,spec,custom,schedule,instructions,"",false);
    }

    static String taskPrompt(String title,String url,String spec,boolean custom,String schedule,String instructions,
                             String saved,boolean english) {
        if (english) {
            String format = custom ? template(spec,saved,true) :
                "Use $generate-daily-card legacy mode, max 18 characters each. 【保研日报 YYYY-MM-DD】政策：待核实｜任务：待核实【完】";
            return "Create and enable a scheduled task named "+title+" at "+schedule+" (Asia/Shanghai). "
                +"Check for duplicates on this page and topic first. Report duplicates instead of creating another task. "
                +"Include these instructions on every run:\n"+instructions+"\nRead "+url+
                " and use $generate-daily-card. Replace the single digest block in place or add it at the top. Preserve other content. "
                +"Use today's Beijing date. If the skill is unavailable report it and follow this format manually. "
                +"Read back and verify the date, fields, limits and end marker, correcting once if needed.\n"+format+
                "\nConfirm creation and the next run only after success, otherwise explain the failure.";
        }
        String format = custom ? template(spec,saved,false) :
            "使用 $generate-daily-card 的保研兼容格式，固定2个字段，依次为政策、任务，每项最多18个字符，禁止换行、链接、竖线和正文内的【】。生成一行【保研日报 YYYY-MM-DD】政策：待核实｜任务：待核实【完】";
        return "请在 ChatGPT 创建并启用一个定时任务「"+title+"」，北京时间 "+schedule+
            "（Asia/Shanghai）。先检查同一页面和主题是否已有任务，已有时请提示我，避免重复创建。\n"+
            "请将以下执行要求完整写入定时任务，确保每次运行都执行：\n"+instructions+
            "\n每次运行必须调用 $generate-daily-card 生成卡片。先读取 "+url+
            " ，仅原位替换该页唯一的对应摘要块，首次写入时放在顶部，保留其他正文。"+
            "日期用当天北京时间，字段名、顺序和结束标记固定。无新增时明确填写，核查失败写待核实。"+
            "技能不可用时报告原因并按下面的模板生成。写完读回检查日期、字段与格式，必要时修正一次。\n"+
            format+"\n以上为任务内容。请实际创建任务，只有在确认创建成功后才回复「定时任务已创建」和下次运行时间；否则说明已有任务或失败原因。";
    }

    static String template(String spec) {
        return template(spec,"",false);
    }

    static String template(String spec,String saved,boolean english) {
        Map<String,String> selected = selection(spec);
        if (selected.isEmpty()) throw new IllegalArgumentException(english ? "Enter at least one keyword" : "请先填写字段名");
        StringBuilder text = new StringBuilder(english ?
            "Use $generate-daily-card with today's Beijing date. Output exactly " + selected.size() +
            " field lines in the given order, using the exact keys and full-width colons. Plain text only. No links, line breaks inside values, bars or brackets. For unknown facts use 待核实."
            : "用 $generate-daily-card 按北京时间生成当天的桌面摘要，替换日期与各字段的值。字段总数为 " + selected.size() + "，字段区必须恰好有 " + selected.size() +
            " 行，逐行照录下列字段名和顺序，不增删、合并或重排。用全角冒号分隔字段名和正文。" +
            "正文每项最多70个字符，不含换行、链接、竖线或【】。缺少事实或核查未完成填待核实。" +
            "仅输出纯文本摘要块，块内无空行、说明或代码围栏。");
        int[] caps = limits(saved,selected.size());
        int index=0;
        text.append(english ? "\nMaximum characters per value (exclude keys, keep 待核实 intact):" :
            "\n各项正文上限（仅计正文，缺失标记“待核实”始终完整保留）：");
        for (String key : selected.keySet()) text.append("\n").append(key).append(" ≤ ").append(caps[index++]);
        text.append("\n【桌面摘要 YYYY-MM-DD】");
        for (String key : selected.keySet()) text.append("\n").append(key).append("：待核实");
        return text.append("\n【完】").toString();
    }
}
