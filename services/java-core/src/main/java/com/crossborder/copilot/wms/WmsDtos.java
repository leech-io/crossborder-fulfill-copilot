package com.crossborder.copilot.wms;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.util.List;

public final class WmsDtos {

    private WmsDtos() {}

    public record InventorySnapshot(
            Long id,
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            String country,
            int seaLeadDays,
            int airLeadDays,
            BigDecimal dailyStorageRateCbm,
            String localSku,
            String skuName,
            String category,
            int availableQty,
            int reservedQty,
            int inTransitQty,
            BigDecimal avgDailySales,
            int ageDays,
            int safetyStockDays,
            BigDecimal unitCostUsd,
            BigDecimal unitCbm,
            int version) {}

    public record SkuFinancialProfile(
            String localSku,
            BigDecimal netMarginPct,
            BigDecimal returnRatePct,
            BigDecimal unitNetProfitUsd) {}

    public record ReplenishmentRecommendation(
            String warehouseCode,
            String warehouseName,
            String localSku,
            String skuName,
            String riskLevel,
            BigDecimal daysOfSupply,
            BigDecimal netMarginPct,
            BigDecimal returnRatePct,
            int availableQty,
            BigDecimal avgDailySales,
            int ageDays,
            int suggestedAirQty,
            int suggestedSeaQty,
            BigDecimal estCostUsd,
            BigDecimal estSavingOrLossUsd,
            String rationale,
            String status) {}

    public record ReplenishmentCalcRequest(
            @NotBlank String warehouseCode,
            @NotBlank String localSku) {}

    public record InventoryRadarResponse(
            int highRiskStockoutCount,
            int negativeMarginBlockedCount,
            int overagedCount,
            BigDecimal nextMonthOveragedStorageUsd,
            List<ReplenishmentRecommendation> items) {}
}
