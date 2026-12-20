package com.crossborder.copilot.interfaces.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ConnectorDtos {

    private ConnectorDtos() {}

    public record UpstreamOrderPayload(
            String platform,
            String marketplace,
            String platformOrderId,
            String orderStatus,
            Instant platformUpdatedAt,
            String destinationCountry,
            String destinationZip,
            String platformSku,
            int quantity,
            BigDecimal amountUsd) {}

    public record PlatformSyncResult(
            String platform,
            int rateLimit429Count,
            int retryAttempts,
            String nextTokenCursor,
            String asyncReportState,
            int ordersSynced,
            int ordersSkippedOutOfOrder,
            int pendingWithoutAddressCount,
            int unmappedSkuIntercepted,
            List<String> eventLogs) {}

    public record MultiPlatformSyncResponse(
            Instant triggeredAt,
            int totalRateLimit429Handled,
            int totalOrdersProcessed,
            int totalUnmappedIntercepted,
            BigDecimal skuMappingCoveragePercent,
            List<PlatformSyncResult> platformResults,
            List<String> recentLogs) {}
}
