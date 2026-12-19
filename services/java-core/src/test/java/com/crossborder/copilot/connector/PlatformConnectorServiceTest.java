package com.crossborder.copilot.connector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.crossborder.copilot.connector.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.connector.ConnectorDtos.PlatformSyncResult;
import com.crossborder.copilot.connector.ConnectorDtos.UpstreamOrderPayload;
import com.crossborder.copilot.oms.OmsRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformConnectorServiceTest {

    @Mock
    private OmsRepository omsRepository;

    @Test
    void shouldApplyUpstreamUpdate_shouldRejectStaleTimestampAndPendingMissingAddress() {
        PlatformConnectorService service = new PlatformConnectorService(List.of(), omsRepository);
        Instant current = Instant.parse("2026-12-19T10:00:00Z");

        UpstreamOrderPayload stale = new UpstreamOrderPayload(
                "AMAZON", "US", "114-1", "Unshipped",
                Instant.parse("2026-12-19T09:50:00Z"), "US", "90015", "SKU1", 1, new BigDecimal("99.00"));
        UpstreamOrderPayload pendingNoZip = new UpstreamOrderPayload(
                "AMAZON", "US", "114-2", "Pending",
                Instant.parse("2026-12-19T10:05:00Z"), "US", null, "SKU1", 1, new BigDecimal("99.00"));
        UpstreamOrderPayload freshUnshipped = new UpstreamOrderPayload(
                "AMAZON", "US", "114-1", "Unshipped",
                Instant.parse("2026-12-19T10:05:00Z"), "US", "90015", "SKU1", 1, new BigDecimal("99.00"));

        assertThat(service.shouldApplyUpstreamUpdate(current, stale)).isFalse();
        assertThat(service.shouldApplyUpstreamUpdate(null, pendingNoZip)).isFalse();
        assertThat(service.shouldApplyUpstreamUpdate(current, freshUnshipped)).isTrue();
    }

    @Test
    void triggerSync_shouldAggregate429RetriesAsyncReportsAndUnmappedSkuIntercepts() {
        PlatformSyncAdapter amazon = new PlatformSyncAdapter() {
            @Override
            public String platformName() {
                return "AMAZON";
            }

            @Override
            public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
                return new PlatformSyncResult(
                        "AMAZON", simulateRateLimit ? 2 : 0, simulateRateLimit ? 2 : 0,
                        "amz_next_tok_09", "DONE", 12, 1, 1, 0,
                        List.of("Amazon SP-API 遇 429 自动指数退避重试成功"));
            }
        };
        PlatformSyncAdapter ml = new PlatformSyncAdapter() {
            @Override
            public String platformName() {
                return "MERCADO_LIBRE";
            }

            @Override
            public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
                return new PlatformSyncResult(
                        "MERCADO_LIBRE", 0, 0, "ml_mx_cur_09", "DONE", 5, 0, 0, 1,
                        List.of("美客多 MX 发现未映射 SKU ML-MX-8821 已入异常队列"));
            }
        };

        when(omsRepository.calculateMappingCoveragePct()).thenReturn(94.7);
        PlatformConnectorService service = new PlatformConnectorService(List.of(amazon, ml), omsRepository);

        MultiPlatformSyncResponse resp = service.triggerSync(true);

        assertThat(resp.totalRateLimit429Handled()).isEqualTo(2);
        assertThat(resp.totalOrdersProcessed()).isEqualTo(17);
        assertThat(resp.totalUnmappedIntercepted()).isEqualTo(1);
        assertThat(resp.skuMappingCoveragePct()).isEqualByComparingTo("94.7");
        assertThat(resp.recentLogs()).hasSize(2);
    }
}
