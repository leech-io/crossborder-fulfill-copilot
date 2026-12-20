package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.PlatformConnectorAppService;
import com.crossborder.copilot.domain.repository.OmsOrderRepository;
import com.crossborder.copilot.domain.repository.PlatformSyncAdapter;
import com.crossborder.copilot.domain.service.UpstreamOrderGuardDomainService;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.PlatformSyncResult;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.UpstreamOrderPayload;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * DDD 应用层实现 · 多平台上游订单/结算同步编排（防乱序/覆盖率计算委托给 UpstreamOrderGuardDomainService）。
 */
@Service
public class PlatformConnectorAppServiceImpl implements PlatformConnectorAppService {

    private static final Logger log = LoggerFactory.getLogger(PlatformConnectorAppServiceImpl.class);

    private final List<PlatformSyncAdapter> adapters;
    private final OmsOrderRepository omsOrderRepository;
    private final UpstreamOrderGuardDomainService upstreamOrderGuardDomainService;
    private final AtomicReference<MultiPlatformSyncResponse> lastSyncSnapshot = new AtomicReference<>();

    public PlatformConnectorAppServiceImpl(
            List<PlatformSyncAdapter> adapters,
            OmsOrderRepository omsOrderRepository,
            UpstreamOrderGuardDomainService upstreamOrderGuardDomainService) {
        this.adapters = adapters;
        this.omsOrderRepository = omsOrderRepository;
        this.upstreamOrderGuardDomainService = upstreamOrderGuardDomainService;
    }

    @Override
    public MultiPlatformSyncResponse triggerSync(boolean simulateRateLimit) {
        List<PlatformSyncResult> results = new ArrayList<>();
        List<String> allLogs = new ArrayList<>();

        for (PlatformSyncAdapter adapter : adapters) {
            PlatformSyncResult result = adapter.syncOrdersAndSettlements(simulateRateLimit);
            results.add(result);
            allLogs.addAll(result.eventLogs());
        }

        int totalRateLimit429 = results.stream().mapToInt(PlatformSyncResult::rateLimit429Count).sum();
        int totalOrders = results.stream().mapToInt(PlatformSyncResult::ordersSynced).sum();
        int totalUnmapped = results.stream().mapToInt(PlatformSyncResult::unmappedSkuIntercepted).sum();
        BigDecimal coveragePercent = upstreamOrderGuardDomainService.calculateMappingCoveragePercent(
                omsOrderRepository.countTotalMappings(),
                omsOrderRepository.countMappedMappings());

        MultiPlatformSyncResponse response = new MultiPlatformSyncResponse(
                Instant.now(),
                totalRateLimit429,
                totalOrders,
                totalUnmapped,
                coveragePercent,
                List.copyOf(results),
                List.copyOf(allLogs));

        lastSyncSnapshot.set(response);
        log.info("multi_platform_sync_done platforms={} rate429={} orders={} unmapped={}",
                results.size(), totalRateLimit429, totalOrders, totalUnmapped);
        return response;
    }

    @Override
    public boolean shouldApplyUpstreamUpdate(Instant existingUpdatedAt, UpstreamOrderPayload incoming) {
        return upstreamOrderGuardDomainService.shouldApplyUpstreamUpdate(existingUpdatedAt, incoming);
    }

    @Override
    public MultiPlatformSyncResponse getLatestStatus() {
        MultiPlatformSyncResponse cached = lastSyncSnapshot.get();
        if (cached != null) {
            return cached;
        }
        return triggerSync(true);
    }
}
