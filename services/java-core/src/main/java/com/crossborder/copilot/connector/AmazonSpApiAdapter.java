package com.crossborder.copilot.connector;

import com.crossborder.copilot.connector.ConnectorDtos.PlatformSyncResult;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AmazonSpApiAdapter implements PlatformSyncAdapter {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override
    public String platformName() {
        return "AMAZON";
    }

    @Override
    public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
        String ts = LocalTime.now().format(FMT);
        List<String> logs = new ArrayList<>();
        int rate429 = 0;
        int retries = 0;

        if (simulateRateLimit) {
            rate429 = 1;
            retries = 1;
            logs.add("[" + ts + "] Amazon SP-API getOrders → 收到 HTTP 429 (x-amzn-RateLimit-Limit=0.0167)，Redis 令牌桶指数退避 2s 重试成功");
        }
        logs.add("[" + ts + "] Amazon Reports API → createReport → IN_PROGRESS → DONE，游标 NextToken(amz_cur_90421) 续拉 12 条结算流水");
        logs.add("[" + ts + "] Pending 订单 #AMZ-90455 无收件邮编暂不派仓，转 Unshipped 后按 platform_updated_at 幂等补齐");

        return new PlatformSyncResult(
                platformName(),
                rate429,
                retries,
                "amz_cur_90421",
                "DONE",
                12,
                1,
                1,
                0,
                List.copyOf(logs));
    }
}
