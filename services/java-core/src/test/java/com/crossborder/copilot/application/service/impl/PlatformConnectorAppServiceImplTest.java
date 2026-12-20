package com.crossborder.copilot.application.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.crossborder.copilot.application.service.PlatformConnectorAppService;
import com.crossborder.copilot.domain.repository.OmsOrderRepository;
import com.crossborder.copilot.domain.repository.PlatformSyncAdapter;
import com.crossborder.copilot.domain.service.UpstreamOrderGuardDomainService;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.PlatformSyncResult;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.UpstreamOrderPayload;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformConnectorAppServiceImplTest {

    @Mock
    private OmsOrderRepository omsOrderRepository;

    private final UpstreamOrderGuardDomainService guardDomainService = new UpstreamOrderGuardDomainService();

    @Test
    void shouldApplyUpstreamUpdate_shouldRejectStaleTimestampAndPendingMissingAddress() {
        PlatformConnectorAppService service = new PlatformConnectorAppServiceImpl(
                List.of(), omsOrderRepository, guardDomainService);
        Instant current = Instant.parse("2026-12-19T10:00:00Z");

        UpstreamOrderPayload stale = new UpstreamOrderPayload(
                "AMAZON", "US", "114-1", "Unshipped",
                Instant.parse("2026-12-19T09:50:00Z"), "US", "90015", "SKU-1", 1, new BigDecimal("99.00"));
        UpstreamOrderPayload pendingWithoutZip = new UpstreamOrderPayload(
                "AMAZON", "US", "114-2", "Pending",
                Instant.parse("2026-12-19T10:05:00Z"), "US", null, "SKU-1", 1, new BigDecimal("99.00"));
        UpstreamOrderPayload freshUnshipped = new UpstreamOrderPayload(
                "AMAZON", "US", "114-1", "Unshipped",
                Instant.parse("2026-12-19T10:05:00Z"), "US", "90015", "SKU-1", 1, new BigDecimal("99.00"));

        assertThat(service.shouldApplyUpstreamUpdate(current, stale)).isFalse();
        assertThat(service.shouldApplyUpstreamUpdate(null, pendingWithoutZip)).isFalse();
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
                        "amazon_next_token_09", "DONE", 12, 1, 1, 0,
                        List.of("Amazon SP-API 遇 429 自动指数退避重试成功"));
            }
        };
        PlatformSyncAdapter mercadoLibre = new PlatformSyncAdapter() {
            @Override
            public String platformName() {
                return "MERCADO_LIBRE";
            }

            @Override
            public PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit) {
                return new PlatformSyncResult(
                        "MERCADO_LIBRE", 0, 0, "mercado_cursor_09", "DONE", 5, 0, 0, 1,
                        List.of("美客多 MX 发现未映射 SKU ML-MX-8821 已入异常队列"));
            }
        };

        when(omsOrderRepository.countTotalMappings()).thenReturn(19);
        when(omsOrderRepository.countMappedMappings()).thenReturn(18);
        PlatformConnectorAppService service = new PlatformConnectorAppServiceImpl(
                List.of(amazon, mercadoLibre), omsOrderRepository, guardDomainService);

        MultiPlatformSyncResponse response = service.triggerSync(true);

        assertThat(response.totalRateLimit429Handled()).isEqualTo(2);
        assertThat(response.totalOrdersProcessed()).isEqualTo(17);
        assertThat(response.totalUnmappedIntercepted()).isEqualTo(1);
        assertThat(response.skuMappingCoveragePercent()).isEqualByComparingTo("94.7");
        assertThat(response.recentLogs()).hasSize(2);
    }
}
