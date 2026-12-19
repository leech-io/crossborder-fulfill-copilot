package com.crossborder.copilot.connector;

import com.crossborder.copilot.connector.ConnectorDtos.PlatformSyncResult;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TikTokShopAdapter implements PlatformSyncAdapter {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override
    public String platformName() {
        return "TIKTOK";
    }

    @Override
    public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
        String ts = LocalTime.now().format(FMT);
        return new PlatformSyncResult(
                platformName(),
                0,
                0,
                "tts_cur_88312",
                "DONE",
                4,
                0,
                0,
                0,
                List.of("[" + ts + "] TikTok Shop 订单增量拉取完成（UTC 标准化 + 乐观锁防乱序），#TTS-88312 命中偏远附加费预警"));
    }
}
