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
}
