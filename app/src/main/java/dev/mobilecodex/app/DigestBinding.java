package dev.mobilecodex.app;

import java.util.*;
import java.util.regex.*;

final class DigestBinding {
    private static final Pattern PAGE = Pattern.compile(
        "https://chatgpt\\.com/space/page_[A-Za-z0-9_-]{8,}(?=$|[\\s/?#)\\]，。])");
    private static final Pattern TASK = Pattern.compile(
        "https://chatgpt\\.com/(?:c|tasks?|scheduled|automations?|schedules?)(?:[/?#][^\\s]*)?");

    static boolean taskLink(String link) {
        return link != null && TASK.matcher(link).matches();
    }

    static List<String> pages(String text) {
        Set<String> links = new LinkedHashSet<>();
        Matcher matches = PAGE.matcher(text);
        while (matches.find()) links.add(matches.group());
        return new ArrayList<>(links);
    }

    static String confirmedPage(String reply,String token,String expected) {
        String[] lines = reply.trim().split("\\r?\\n");
        if (lines.length != 3 || !lines[0].trim().equals("WELWISH_CREATED "+token)) return null;
        String page = lines[1].trim();
        if (!PAGE.matcher(page).matches() || !lines[2].matches("NEXT \\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}")) return null;
        try {
            java.time.LocalDateTime.parse(lines[2].substring(5).replace(' ','T'));
        } catch (java.time.format.DateTimeParseException invalid) { return null; }
        if (!expected.isEmpty() && !page.equals(expected.replaceFirst("/$",""))) return null;
        return page;
    }

    static String request(String title,String link,String spec,boolean custom,String schedule,
                          String instructions,String limits,boolean english,String token) {
        String target = link.isEmpty() ? "WELWISH_PAGE_URL" : link;
        String setup = "";
        if (link.isEmpty()) {
            setup = english
                ? "First check for a matching task by name and topic. Stop if one exists. Create a private ChatGPT Page named after this card. Write today's initial summary using the specified fields, using 待核实 for unknown values. Substitute the actual page URL for WELWISH_PAGE_URL in the saved task. Stop if page creation fails.\n"
                : "先按名称和主题检查重复任务，已有则停止并说明。新建以卡片名称命名的私人 ChatGPT 页面，按下方字段写入今天的首份摘要，未知值填待核实。将任务中的 WELWISH_PAGE_URL 替换为真实页面链接。页面创建失败时停止。\n";
        }
        String receipt = english
            ? "\nFor this setup reply only, after verifying the enabled task, its page URL and next Beijing run, return exactly three plain text lines. Replace the placeholders with the actual values. Never return this receipt for duplicates or failures."
            : "\n仅本次创建回复遵循以下格式。核实任务已启用、写入页面地址正确且下次运行时间明确后，严格返回三行纯文本，替换页面地址和北京时间。重复或失败时只说明原因，禁止返回成功标记。";
        return setup + DigestFields.taskPrompt(title,target,spec,custom,schedule,instructions,limits,english)
            + receipt + "\nWELWISH_CREATED " + token + "\nhttps://chatgpt.com/space/page_ID\nNEXT YYYY-MM-DD HH:mm";
    }
}
