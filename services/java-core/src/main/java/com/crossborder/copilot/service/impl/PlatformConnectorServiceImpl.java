package com.crossborder.copilot.service.impl;

import com.crossborder.copilot.dto.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.dto.ConnectorDtos.PlatformSyncResult;
import com.crossborder.copilot.dto.ConnectorDtos.UpstreamOrderPayload;
import com.crossborder.copilot.mapper.OmsMapper;
import com.crossborder.copilot.service.PlatformConnectorService;
import com.crossborder.copilot.service.adapter.PlatformSyncAdapter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PlatformConnectorServiceImpl implements PlatformConnectorService {

    private static final Logger log = LoggerFactory.getLogger(PlatformConnectorServiceImpl.class);

    private final List<PlatformSyncAdapter> adapters;
    private final OmsMapper omsMapper;
    private final AtomicReference<MultiPlatformSyncResponse> lastSyncSnapshot = new AtomicReference<>();

    public PlatformConnectorServiceImpl(List<PlatformSyncAdapter> adapters, OmsMapper omsMapper) {
        this.adapters = adapters;
        this.omsMapper = omsMapper;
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
        BigDecimal coveragePercent = calculateMappingCoveragePercent();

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

    /**
     * Guards OMS against two real-world upstream sync traps:
     * 1. Amazon Pending orders that do not yet expose shipping ZIP/address cannot enter allocation.
     * 2. Out-of-order callbacks carrying an older platform_updated_at must never overwrite newer state.
     */
    @Override
    public boolean shouldApplyUpstreamUpdate(Instant existingUpdatedAt, UpstreamOrderPayload incoming) {
        if (incoming == null || incoming.platformUpdatedAt() == null) {
            return false;
        }
        if ("Pending".equalsIgnoreCase(incoming.orderStatus())
                && (incoming.destinationZip() == null || incoming.destinationZip().isBlank())) {
            return false;
        }
        if (existingUpdatedAt != null && !incoming.platformUpdatedAt().isAfter(existingUpdatedAt)) {
            return false;
        }
        return true;
    }

    @Override
    public MultiPlatformSyncResponse getLatestStatus() {
        MultiPlatformSyncResponse cached = lastSyncSnapshot.get();
        if (cached != null) {
            return cached;
        }
        return triggerSync(true);
    }

    private BigDecimal calculateMappingCoveragePercent() {
        int totalMappings = omsMapper.countTotalMappings();
        if (totalMappings == 0) {
            return new BigDecimal("100.0");
        }
        int mappedCount = omsMapper.countMappedMappings();
        return BigDecimal.valueOf(mappedCount)
                .multiply(new BigDecimal("100"))
                .divide(BigDecimal.valueOf(totalMappings), 1, RoundingMode.HALF_UP);
    }
}
