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

    static String copiedPage(String text,String expected,long started,long copied) {
        if (started<=0 || copied<=started || text==null) return null;
        return pageFromClipboard(text,expected);
    }

    static String pageFromClipboard(String text,String expected) {
        if (text==null || text.length()>4096) return null;
        String link=text.replace("\u200B","").replace("\uFEFF","").trim();
        if (link.startsWith("<") && link.endsWith(">")) link=link.substring(1,link.length()-1);
        if (link.startsWith("[") && link.endsWith(")")) {
            int split=link.indexOf("](");
            if (split<1 || link.indexOf("](",split+2)>=0) return null;
            String label=link.substring(1,split);
            link=link.substring(split+2,link.length()-1);
            if (label.contains("://") && !label.equals(link)) return null;
        }
        if (!link.matches("https://chatgpt[.]com/space/page_[A-Za-z0-9_-]{8,}/?(?:[?#][^\\s]*)?")) return null;
        String page=link.split("[?#]",2)[0].replaceFirst("/$","");
        if (!expected.isEmpty() && !page.equals(expected.replaceFirst("/$",""))) return null;
        return page;
    }

    static String request(String title,String link,String spec,boolean custom,String schedule,
                          String instructions,String limits,boolean english) {
        String target = link.isEmpty() ? "WELWISH_PAGE_URL" : link;
        String setup = "";
        if (link.isEmpty()) {
            setup = english
                ? "First check for a matching task by name and topic. Stop if one exists. Create a private ChatGPT Page named after this card. Write today's initial summary using the specified fields, using 待核实 for unknown values. Substitute the actual page URL for WELWISH_PAGE_URL in the saved task. Stop if page creation fails.\n"
                : "先按名称和主题检查重复任务，已有则停止并说明。新建以卡片名称命名的私人 ChatGPT 页面，按下方字段写入今天的首份摘要，未知值填待核实。将任务中的 WELWISH_PAGE_URL 替换为真实页面链接。页面创建失败时停止。\n";
        }
        String receipt = english
            ? "\nFor this setup only, verify the task is enabled, its next Beijing run and target page. On success reply with only the private page URL (https://chatgpt.com/space/page_ followed by its real ID), plain text on one line. On failure or duplicate, explain the reason without a URL."
            : "\n仅本次创建时，核实任务已启用、下次北京时间和目标页面。成功时只回复一行真实的私人页面链接（https://chatgpt.com/space/page_ 后接实际 ID），使用纯文本。失败或重复时只说明原因，不返回链接。";
        return setup + DigestFields.taskPrompt(title,target,spec,custom,schedule,instructions,limits,english) + receipt;
    }
}
