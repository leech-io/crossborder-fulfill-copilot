package com.crossborder.copilot.interfaces.dto;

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
            BigDecimal dailyStorageRatePerCubicMeter,
            String localSku,
            String skuName,
            String category,
            int availableQuantity,
            int reservedQuantity,
            int inTransitQuantity,
            BigDecimal averageDailySales,
            int ageDays,
            int safetyStockDays,
            BigDecimal unitCostUsd,
            BigDecimal unitCubicMeters,
            int version) {}

    public record SkuFinancialProfile(
            String localSku,
            BigDecimal netMarginPercent,
            BigDecimal returnRatePercent,
            BigDecimal unitNetProfitUsd) {}

    public record ReplenishmentRecommendation(
            String warehouseCode,
            String warehouseName,
            String localSku,
            String skuName,
            String riskLevel,
            BigDecimal daysOfSupply,
            BigDecimal netMarginPercent,
            BigDecimal returnRatePercent,
            int availableQuantity,
            BigDecimal averageDailySales,
            int ageDays,
            int suggestedAirQuantity,
            int suggestedSeaQuantity,
            BigDecimal estimatedCostUsd,
            BigDecimal estimatedImpactUsd,
            String rationale,
            String status) {}

    public record ReplenishmentCalculationRequest(
            @NotBlank String warehouseCode,
            @NotBlank String localSku) {}

    public record InventoryRadarResponse(
            int highRiskOutOfStockCount,
            int negativeMarginBlockedCount,
            int agedInventoryCount,
            BigDecimal nextMonthAgedStorageUsd,
            List<ReplenishmentRecommendation> items) {}
}
