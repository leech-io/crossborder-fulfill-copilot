package com.crossborder.copilot.infrastructure.adapter;

import com.crossborder.copilot.domain.repository.PlatformSyncAdapter;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.PlatformSyncResult;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AmazonSpApiAdapter implements PlatformSyncAdapter {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override
    public String platformName() {
        return "AMAZON";
    }

    @Override
    public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
        String timestamp = LocalTime.now().format(TIME_FORMATTER);
        List<String> logs = new ArrayList<>();
        int rateLimitCount = 0;
        int retries = 0;

        if (simulateRateLimit) {
            rateLimitCount = 1;
            retries = 1;
            logs.add("[" + timestamp + "] Amazon SP-API getOrders → 收到 HTTP 429，Redis 令牌桶指数退避 2s 重试成功");
        }
        logs.add("[" + timestamp + "] Amazon Reports API → createReport → IN_PROGRESS → DONE，游标 NextToken 续拉 12 条结算流水");
        logs.add("[" + timestamp + "] Pending 订单 #AMZ-90455 无收件邮编暂不派仓，转 Unshipped 后按 platform_updated_at 幂等补齐");

        return new PlatformSyncResult(
                platformName(),
                rateLimitCount,
                retries,
                "amazon_cursor_90421",
                "DONE",
                12,
                1,
                1,
                0,
                List.copyOf(logs));
    }
}
