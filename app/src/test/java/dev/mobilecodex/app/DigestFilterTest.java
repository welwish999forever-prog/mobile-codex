package dev.mobilecodex.app;

import org.junit.Test;
import java.time.Instant;
import static org.junit.Assert.*;

public class DigestFilterTest {
    private final long now = Instant.parse("2026-12-13T16:01:00Z").toEpochMilli();
    @Test public void rejectsChatAndOldResults() {
        for (String message : new String[]{"更新检测有 6 小时的冷却时间。", "保研通知测试",
            "保研 12/13 政策：无\n任务：无", "保研 12/14 政策：无", "示例：保研 12/14 政策：无 任务：无"})
            assertNull(DigestFilter.match("保研","每日保研情报",message,now));
    }
    @Test public void acceptsDailyOnly() {
        String report = "保研 12/14 政策：核查未完成\n任务：待核实，页面未同步";
        assertEquals(report,DigestFilter.match("保研","ChatGPT",report,now));
        assertEquals(report,DigestFilter.match("保研","ChatGPT",report.replace('\n',' '),now));
        assertEquals("正文",DigestFilter.match("比赛","比赛通知","正文",now));
    }
    @Test public void readsOnlyThisBeijingDay() {
        String line = "【保研日报 2026-12-14】政策：暂未发现新增，部分待核｜任务：今日无已确认安排【完】";
        java.util.regex.Matcher block = java.util.regex.Pattern.compile(DigestFilter.BLOCK).matcher("导语"+line+"其他内容");
        assertTrue(block.find());
        assertEquals(line,block.group());
        String old = line.replace("12-14","12-13");
        assertEquals("保研 12/14 政策：暂未发现新增，部分待核\n任务：今日无已确认安排",
            DigestFilter.fromPage("标题\n"+old+"\n"+line+"\n往届参考",now));
        assertNull(DigestFilter.fromPage(old,now));
        assertNull(DigestFilter.fromPage(line.replace("【完】",""),now));
        assertNull(DigestFilter.fromPage(line+line.replace("待核","待查"),now));
        assertFalse(DigestFilter.current(now-120000,now));
    }
    @Test public void customDailyFields() {
        String page="【桌面摘要 2026-12-14】\n- 今日推进：核对物料\n* 截止时间: 明天\n【完】";
        assertTrue(java.util.regex.Pattern.compile(DigestFields.BLOCK).matcher(page).find());
        String body=DigestFields.extract(page,now);
        assertEquals("截止：明天\n今日推进：核对物料\n任务：页面未提供",
            DigestFields.display(body,"截止时间=截止\n今日推进\n任务"));
        assertNull(DigestFields.extract(page,now-120000));
        assertNull(DigestFields.extract(page.replace("【完】",""),now));
        assertEquals("截止时间：内容冲突，请查看原页",DigestFields.display(body+"\n截止时间：今天","截止时间"));
        assertTrue(DigestFields.template("截止时间=截止").contains("截止时间：待核实"));
        assertEquals("行动：今日无安排",DigestFields.display("保研 12/14 政策：无\n任务：今日无安排","任务=行动"));
    }
    @Test public void taskKeepsSourceFieldsAndSkill() {
        String prompt = DigestFields.taskPrompt("备赛","https://chatgpt.com/space/demo",
            "今日推进\n报名截止=截止",true,"每天 08:00","检查报名通知");
        assertTrue(prompt.contains("$generate-daily-card"));
        assertTrue(prompt.contains("每天 08:00"));
        assertTrue(prompt.contains("https://chatgpt.com/space/demo"));
        assertTrue(prompt.contains("今日推进：待核实\n报名截止：待核实"));
        assertTrue(DigestFields.taskPrompt("保研","demo","",false,"每周一 09:00","查公告")
            .contains("【保研日报 YYYY-MM-DD】"));
    }
    @Test public void strictDailyCardProtocol() {
        for (int n : new int[]{1,2,3,5,10,50}) {
            java.util.List<String> fields = new java.util.ArrayList<>();
            for (int i=0;i<n;i++) fields.add("项目"+i+"=显示"+i);
            String spec = String.join("\n",fields);
            String prompt = DigestFields.template(spec);
            assertTrue(prompt.contains("正文每项最多70个字符"));
            assertTrue(prompt.contains("恰好有 "+n+" 行"));
            String page = prompt.replace("YYYY-MM-DD","2026-12-14").replace("待核实","时间：18:00");
            String body = DigestFields.extract(page,now);
            assertTrue(DigestFields.matchesConfig(body,spec));
            assertTrue(DigestFields.display(body,spec).startsWith("显示0：时间：18:00"));
            assertFalse(DigestFields.matchesConfig(body+"\n项目0：重复",spec));
        }
        for (String invalid : new String[]{"甲：值","乙：值\n甲：值","甲：值\n甲：值",
                "甲：值\n乙：www.example.com","甲：值\n乙：换\u2028行","甲：值\n乙："+"数".repeat(71)})
            assertFalse(DigestFields.matchesConfig(invalid,"甲\n乙"));
        assertTrue(DigestFields.matchesConfig("甲："+"🧪".repeat(70),"甲"));
    }
    @Test public void perFieldLimits() {
        String spec = "进度=简报\n截止";
        String body = "进度：🧪甲乙\n截止：今天";
        assertTrue(DigestFields.matchesConfig(body,spec,"3,2"));
        assertFalse(DigestFields.matchesConfig(body,spec,"2,2"));
        assertFalse(DigestFields.matchesConfig(body,spec,"3,1"));
        assertTrue(DigestFields.matchesConfig("进度：待核实\n截止：今",spec,"1,1"));
        assertEquals("简报：🧪甲\n截止：今",DigestFields.display(body,spec,"2,1",false));
        assertEquals("简报：🧪甲乙\n截止：今天",DigestFields.display(body,spec,"",false));
        for (boolean english : new boolean[]{true,false}) {
            String prompt = DigestFields.taskPrompt("A","url",spec,true,"08:00","check","2,1",english);
            assertTrue(prompt.contains("进度 ≤ 2\n截止 ≤ 1"));
            assertFalse(prompt.contains("简报"));
        }
    }

    @Test public void migratedAdmissionsReadsBothFormats() {
        String legacy = "【保研日报 2026-12-14】政策：核查中｜任务：今天18:00【完】";
        String fields = "政策：核查中\n任务：今天18:00";
        String current = "【桌面摘要 2026-12-14】\n政策：已核对\n任务：明天\n【完】";
        assertEquals(fields,DigestFilter.summary(legacy,now,true,true));
        assertEquals("政策：已核对\n任务：明天",DigestFilter.summary(legacy+current,now,true,true));
        assertNull(DigestFilter.summary(legacy,now,true,false));
        assertNull(DigestFilter.summary(legacy,now-120000,true,true));
        assertEquals("保研日报 2026-12-14\n"+fields+"\n正文",DigestFilter.readableReport(legacy+"\n正文"));
        String notification = DigestFilter.match("每日保研情报","","保研 12/14 "+fields,now);
        assertEquals(fields,DigestFilter.stripDate(notification));
        assertEquals("行动：今天18:00\n政策：核查中",
            DigestFields.display(notification,"任务=行动\n政策","18,18",false));
    }
    @Test public void dailyTaskBinding() {
        String page = "https://chatgpt.com/space/page_1234567890abcdef";
        assertEquals(page,DigestBinding.copiedPage(page+"/?x=1","",10,11));
        assertEquals(page,DigestBinding.copiedPage(page,page+"/",10,11));
        assertNull(DigestBinding.copiedPage(page,"",10,9));
        assertNull(DigestBinding.copiedPage(page,"",10,0));
        assertEquals(page,DigestBinding.pageFromClipboard(page,""));
        assertEquals(page,DigestBinding.copiedPage("[Page]("+page+")","",10,11));
        assertEquals(page,DigestBinding.copiedPage("<"+page+">","",10,11));
        assertNull(DigestBinding.pageFromClipboard("["+page+"2]("+page+")",""));
        assertNull(DigestBinding.pageFromClipboard(page+" "+page,""));
        assertNull(DigestBinding.copiedPage(page,"",0,11));
        assertNull(DigestBinding.copiedPage(page,page+"2",10,11));
        assertNull(DigestBinding.copiedPage("https://chatgpt.com/c/abc","",10,11));
        assertNull(DigestBinding.copiedPage(page.replace("chatgpt.com","chatgpt.com.example.org"),"",10,11));
        assertNull(DigestBinding.copiedPage(page+"\n"+page,"",10,11));
        assertEquals(java.util.List.of(page,page+"2"),DigestBinding.pages(page+"?x=1\n"+page+"\n"+page+"2"));
        assertTrue(DigestBinding.taskLink("https://chatgpt.com/c/abc"));
        assertTrue(DigestBinding.taskLink("https://chatgpt.com/tasks/abc"));
        assertFalse(DigestBinding.taskLink("https://chatgpt.com.evil.test/tasks/abc"));
        for (boolean english : new boolean[]{true,false}) {
            String prompt = DigestBinding.request("Demo","","标题=名称\n时间",true,"08:00","check","8,20",english);
            assertTrue(prompt.contains("$generate-daily-card"));
            assertTrue(prompt.contains("标题 ≤ 8\n时间 ≤ 20"));
            assertNull(DigestBinding.copiedPage(prompt,"",10,11));
            assertTrue(prompt.contains("WELWISH_PAGE_URL"));
        }
    }
}
