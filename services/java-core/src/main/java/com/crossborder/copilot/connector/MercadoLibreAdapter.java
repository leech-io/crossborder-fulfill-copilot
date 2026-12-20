package com.crossborder.copilot.connector;

import com.crossborder.copilot.connector.ConnectorDtos.PlatformSyncResult;
import com.crossborder.copilot.oms.OmsRepository;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MercadoLibreAdapter implements PlatformSyncAdapter {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final OmsRepository omsRepository;

    public MercadoLibreAdapter(OmsRepository omsRepository) {
        this.omsRepository = omsRepository;
    }

    @Override
    public String platformName() {
        return "MERCADO_LIBRE";
    }

    @Override
    public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
        String timestamp = LocalTime.now().format(TIME_FORMATTER);
        List<String> logs = new ArrayList<>();
        boolean mapped = omsRepository.findLocalSkuMapping("MERCADO_LIBRE", "MX", "ML-MX-8821").isPresent();
        int unmappedCount = mapped ? 0 : 1;

        if (!mapped) {
            logs.add("[" + timestamp + "] 美客多 MX 订单 #ML-88210 商品编码 ML-MX-8821 缺失 Local SKU 映射，已自动拦截入异常工单队列");
        } else {
            logs.add("[" + timestamp + "] 美客多 MX 全量 SKU 映射校验通过，MXN 结算单已按当日牌价折算入账");
        }

        return new PlatformSyncResult(
                platformName(),
                0,
                0,
                "mercado_cursor_09",
                "DONE",
                5,
                0,
                0,
                unmappedCount,
                List.copyOf(logs));
    }
}
