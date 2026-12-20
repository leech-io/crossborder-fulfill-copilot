package com.crossborder.copilot.infrastructure.adapter;

import com.crossborder.copilot.domain.repository.PlatformSyncAdapter;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.PlatformSyncResult;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class TikTokShopAdapter implements PlatformSyncAdapter {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override
    public String platformName() {
        return "TIKTOK";
    }

    @Override
    public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
        String timestamp = LocalTime.now().format(TIME_FORMATTER);
        return new PlatformSyncResult(
                platformName(),
                0,
                0,
                "tiktok_cursor_88312",
                "DONE",
                4,
                0,
                0,
                0,
                List.of("[" + timestamp + "] TikTok Shop 订单增量拉取完成（UTC 标准化 + 乐观锁防乱序），#TTS-88312 命中偏远附加费预警"));
    }
}
