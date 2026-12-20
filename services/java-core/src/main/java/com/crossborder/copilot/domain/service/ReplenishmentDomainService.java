package com.crossborder.copilot.domain.service;

import com.crossborder.copilot.domain.model.InventoryItem;
import com.crossborder.copilot.domain.model.SkuFinancialHealth;
import com.crossborder.copilot.interfaces.dto.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.interfaces.dto.WmsDtos.SkuFinancialProfile;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * DDD 领域服务 · 海空协同补货与财务净毛利熔断引擎（零 Spring / MyBatis 依赖）。
 *
 * <p>严格遵循内部 SOP 两条硬护栏：
 * 1. 近 30 天财务净毛利 < 0% 或退货率 > 20% → 强制阻断补货（NEGATIVE_MARGIN_BLOCKED）；
 * 2. 库龄 > 180 天 → 禁止补货，转为促销清仓或跨仓调拨（AGED）；
 * 3. 健康毛利商品按确定性海空协同公式精确计算补货量。
 */
public class ReplenishmentDomainService {

    public static final String RISK_OUT_OF_STOCK_HIGH = "OUT_OF_STOCK_HIGH";
    public static final String RISK_NEGATIVE_MARGIN_BLOCKED = "NEGATIVE_MARGIN_BLOCKED";
    public static final String RISK_AGED = "AGED";
    public static final String RISK_HEALTHY = "HEALTHY";

    private static final BigDecimal AIR_FREIGHT_SURCHARGE_PER_UNIT = new BigDecimal("8.50");

    public ReplenishmentRecommendation evaluate(InventoryItem item, SkuFinancialHealth financialHealth) {
        InventorySnapshot inventory = item.snapshot();
        SkuFinancialProfile finance = financialHealth.profile();
        BigDecimal daysOfSupply = item.calculateDaysOfSupply();

        // 护栏 1：财务净毛利体检未通过（负毛利或高退货率）一票否决
        if (financialHealth.isReplenishmentBlocked()) {
            BigDecimal estimatedMonthlyLoss = financialHealth.estimateMonthlyProfitOrLossUsd(
                    inventory.averageDailySales());
            String rationale = String.format(
                    "财务净毛利体检未通过（负毛利 %.2f%%，近30天退货率 %.2f%%，单件净亏 $%s），系统自动阻断盲目补货并建议核查 FBA 费用与质量问题",
                    finance.netMarginPercent(), finance.returnRatePercent(), finance.unitNetProfitUsd().abs());
            return new ReplenishmentRecommendation(
                    inventory.warehouseCode(), inventory.warehouseName(), inventory.localSku(), inventory.skuName(),
                    RISK_NEGATIVE_MARGIN_BLOCKED, daysOfSupply, finance.netMarginPercent(), finance.returnRatePercent(),
                    inventory.availableQuantity(), inventory.averageDailySales(), inventory.ageDays(),
                    0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), estimatedMonthlyLoss, rationale, "BLOCKED");
        }

        // 护栏 2：超龄库存（>180 天）禁止补货，输出清仓/调拨止损测算
        if (item.isAgedOverThreshold()) {
            BigDecimal monthlyStorageFee = item.estimateMonthlyAgedStorageFeeUsd();
            BigDecimal estimatedLiquidationNet = item.estimateLiquidationNetRecoveryUsd();
            String rationale = String.format(
                    "库龄已达 %d 天（超 180 天超龄红线），下月预计长期仓储费约 $%s；禁止补货，建议站内促销清仓或跨仓调拨，预计净回款 $%s",
                    inventory.ageDays(), monthlyStorageFee, estimatedLiquidationNet);
            return new ReplenishmentRecommendation(
                    inventory.warehouseCode(), inventory.warehouseName(), inventory.localSku(), inventory.skuName(),
                    RISK_AGED, daysOfSupply, finance.netMarginPercent(), finance.returnRatePercent(),
                    inventory.availableQuantity(), inventory.averageDailySales(), inventory.ageDays(),
                    0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), estimatedLiquidationNet, rationale, "PENDING");
        }

        // 确定性海空协同补货公式
        int coverageTargetDays = inventory.seaLeadDays() + inventory.safetyStockDays();
        BigDecimal targetTotalUnits = inventory.averageDailySales().multiply(BigDecimal.valueOf(coverageTargetDays));
        int netShortfall = Math.max(
                0,
                targetTotalUnits.setScale(0, RoundingMode.CEILING).intValue() - item.currentPipelineUnits());

        boolean highStockOutRisk = daysOfSupply.compareTo(BigDecimal.valueOf(inventory.safetyStockDays())) < 0
                || daysOfSupply.compareTo(BigDecimal.valueOf(inventory.seaLeadDays() / 2)) < 0;

        int airBridgeDays = Math.max(0, inventory.airLeadDays() + 7 - daysOfSupply.intValue());
        int suggestedAirQuantity = highStockOutRisk
                ? Math.min(netShortfall, Math.max(30, inventory.averageDailySales()
                        .multiply(BigDecimal.valueOf(airBridgeDays))
                        .setScale(0, RoundingMode.CEILING)
                        .intValue()))
                : 0;
        int suggestedSeaQuantity = Math.max(0, netShortfall - suggestedAirQuantity);

        BigDecimal estimatedCost = inventory.unitCostUsd()
                .multiply(BigDecimal.valueOf(suggestedAirQuantity + suggestedSeaQuantity))
                .add(AIR_FREIGHT_SURCHARGE_PER_UNIT.multiply(BigDecimal.valueOf(suggestedAirQuantity)))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal estimatedGrossSaving = finance.unitNetProfitUsd()
                .multiply(BigDecimal.valueOf(suggestedAirQuantity))
                .setScale(2, RoundingMode.HALF_UP);

        String riskLevel = highStockOutRisk ? RISK_OUT_OF_STOCK_HIGH : RISK_HEALTHY;
        String rationale = highStockOutRisk
                ? String.format("可售仅 %.2f 天（财务净毛利 +%.2f%% 健康），建议空运应急 %d 件衔接海运 %d 天头程 + 海运常规补货 %d 件",
                        daysOfSupply, finance.netMarginPercent(),
                        suggestedAirQuantity, inventory.seaLeadDays(), suggestedSeaQuantity)
                : String.format("库存周转健康（可售 %.2f 天，净毛利 +%.2f%%），无需空运，按海运常规补货 %d 件即可",
                        daysOfSupply, finance.netMarginPercent(), suggestedSeaQuantity);

        return new ReplenishmentRecommendation(
                inventory.warehouseCode(), inventory.warehouseName(), inventory.localSku(), inventory.skuName(),
                riskLevel, daysOfSupply, finance.netMarginPercent(), finance.returnRatePercent(),
                inventory.availableQuantity(), inventory.averageDailySales(), inventory.ageDays(),
                suggestedAirQuantity, suggestedSeaQuantity, estimatedCost, estimatedGrossSaving, rationale,
                highStockOutRisk ? "PENDING" : "APPROVED");
    }
}
