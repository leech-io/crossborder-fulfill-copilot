package com.crossborder.copilot.interfaces.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class FinDtos {

    private FinDtos() {}

    public record SettlementEntry(
            Long id,
            String settlementId,
            String transactionId,
            String platform,
            String marketplace,
            String orderNo,
            String localSku,
            String feeType,
            String currency,
            BigDecimal amountOriginal,
            BigDecimal fxRateToUsd,
            BigDecimal amountUsd,
            BigDecimal expectedUsd,
            BigDecimal varianceUsd,
            String reconcileStatus,
            String varianceReason,
            Instant settledAt) {}

    public record VarianceClaimItem(
            String settlementId,
            String transactionId,
            String platform,
            String marketplace,
            String orderNo,
            String localSku,
            String feeType,
            BigDecimal varianceUsd,
            String reason,
            String recommendedAction) {}

    public record ReconciliationSummaryResponse(
            int openVarianceCount,
            BigDecimal totalOpenVarianceUsd,
            BigDecimal totalClaimableUsd,
            List<VarianceClaimItem> variances) {}
}
