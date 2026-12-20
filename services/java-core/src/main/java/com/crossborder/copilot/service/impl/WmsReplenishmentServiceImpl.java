package com.crossborder.copilot.service.impl;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.dto.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.dto.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.dto.WmsDtos.SkuFinancialProfile;
import com.crossborder.copilot.mapper.WmsMapper;
import com.crossborder.copilot.service.WmsReplenishmentService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WmsReplenishmentServiceImpl implements WmsReplenishmentService {

    private static final Logger log = LoggerFactory.getLogger(WmsReplenishmentServiceImpl.class);
    private static final BigDecimal MAX_HEALTHY_RETURN_RATE_PERCENT = new BigDecimal("20.00");
    private static final int AGED_INVENTORY_THRESHOLD_DAYS = 180;
    private static final BigDecimal AIR_FREIGHT_SURCHARGE_PER_UNIT = new BigDecimal("8.50");
    private static final String RISK_OUT_OF_STOCK_HIGH = "OUT_OF_STOCK_HIGH";
    private static final String RISK_NEGATIVE_MARGIN_BLOCKED = "NEGATIVE_MARGIN_BLOCKED";
    private static final String RISK_AGED = "AGED";
    private static final String RISK_HEALTHY = "HEALTHY";

    private final WmsMapper wmsMapper;

    public WmsReplenishmentServiceImpl(WmsMapper wmsMapper) {
        this.wmsMapper = wmsMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryRadarResponse getInventoryRadar() {
        List<ReplenishmentRecommendation> plans = wmsMapper.findReplenishmentPlans();
        int highRiskOutOfStockCount = (int) plans.stream()
                .filter(plan -> RISK_OUT_OF_STOCK_HIGH.equals(plan.riskLevel()))
                .count();
        int negativeMarginBlockedCount = (int) plans.stream()
                .filter(plan -> RISK_NEGATIVE_MARGIN_BLOCKED.equals(plan.riskLevel()))
                .count();
        int agedInventoryCount = (int) plans.stream()
                .filter(plan -> RISK_AGED.equals(plan.riskLevel()))
                .count();
        BigDecimal nextMonthAgedStorageUsd = new BigDecimal("1240.00");

        return new InventoryRadarResponse(
                highRiskOutOfStockCount,
                negativeMarginBlockedCount,
                agedInventoryCount,
                nextMonthAgedStorageUsd,
                List.copyOf(plans));
    }

    @Override
    @Transactional(readOnly = true)
    public ReplenishmentRecommendation calculateReplenishment(ReplenishmentCalculationRequest request) {
        InventorySnapshot inventory = wmsMapper.findInventory(request.warehouseCode(), request.localSku())
                .orElseThrow(() -> DomainException.notFound(
                        "Inventory not found: warehouse=" + request.warehouseCode() + ", sku=" + request.localSku()));

        SkuFinancialProfile finance = wmsMapper.findSkuFinancialProfile(request.localSku())
                .orElse(new SkuFinancialProfile(
                        request.localSku(),
                        new BigDecimal("15.00"),
                        new BigDecimal("4.00"),
                        new BigDecimal("12.00")));

        BigDecimal daysOfSupply = inventory.averageDailySales().compareTo(BigDecimal.ZERO) > 0
                ? BigDecimal.valueOf(inventory.availableQuantity())
                        .divide(inventory.averageDailySales(), 2, RoundingMode.HALF_UP)
                : new BigDecimal("999.00");

        // Guardrail 1: Block replenishment if verified 30-day net margin < 0 or return rate > 20%
        if (finance.netMarginPercent().compareTo(BigDecimal.ZERO) < 0
                || finance.returnRatePercent().compareTo(MAX_HEALTHY_RETURN_RATE_PERCENT) > 0) {
            BigDecimal estimatedMonthlyLoss = finance.unitNetProfitUsd()
                    .multiply(inventory.averageDailySales())
                    .multiply(new BigDecimal("30"))
                    .setScale(2, RoundingMode.HALF_UP);
            String rationale = String.format(
                    "财务净毛利体检未通过（负毛利 %.2f%%，近30天退货率 %.2f%%，单件净亏 $%s），系统自动阻断盲目补货并建议核查 FBA 费用与质量问题",
                    finance.netMarginPercent(), finance.returnRatePercent(), finance.unitNetProfitUsd().abs());
            log.warn("replenishment_blocked_negative_margin warehouse={} sku={} margin={}% returnRate={}%",
                    inventory.warehouseCode(), inventory.localSku(),
                    finance.netMarginPercent(), finance.returnRatePercent());
            return new ReplenishmentRecommendation(
                    inventory.warehouseCode(), inventory.warehouseName(), inventory.localSku(), inventory.skuName(),
                    RISK_NEGATIVE_MARGIN_BLOCKED, daysOfSupply, finance.netMarginPercent(), finance.returnRatePercent(),
                    inventory.availableQuantity(), inventory.averageDailySales(), inventory.ageDays(),
                    0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), estimatedMonthlyLoss, rationale, "BLOCKED");
        }

        // Guardrail 2: Aged inventory (> 180 days) -> liquidation/transfer instead of replenishment
        if (inventory.ageDays() > AGED_INVENTORY_THRESHOLD_DAYS) {
            BigDecimal monthlyStorageFee = inventory.unitCubicMeters()
                    .multiply(BigDecimal.valueOf(inventory.availableQuantity()))
                    .multiply(inventory.dailyStorageRatePerCubicMeter())
                    .multiply(new BigDecimal("30"))
                    .multiply(new BigDecimal("3.5"))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal estimatedLiquidationNet = inventory.unitCostUsd()
                    .multiply(BigDecimal.valueOf(inventory.availableQuantity()))
                    .multiply(new BigDecimal("0.60"))
                    .setScale(2, RoundingMode.HALF_UP);
            String rationale = String.format(
                    "库龄已达 %d 天（超 180 天超龄红线），下月预计长期仓储费约 $%s；禁止补货，建议站内促销清仓或跨仓调拨，预计净回款 $%s",
                    inventory.ageDays(), monthlyStorageFee, estimatedLiquidationNet);
            return new ReplenishmentRecommendation(
                    inventory.warehouseCode(), inventory.warehouseName(), inventory.localSku(), inventory.skuName(),
                    RISK_AGED, daysOfSupply, finance.netMarginPercent(), finance.returnRatePercent(),
                    inventory.availableQuantity(), inventory.averageDailySales(), inventory.ageDays(),
                    0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), estimatedLiquidationNet, rationale, "PENDING");
        }

        // Deterministic sea + air replenishment formula
        int coverageTargetDays = inventory.seaLeadDays() + inventory.safetyStockDays();
        BigDecimal targetTotalUnits = inventory.averageDailySales().multiply(BigDecimal.valueOf(coverageTargetDays));
        int currentPipeline = inventory.availableQuantity() + inventory.inTransitQuantity();
        int netShortfall = Math.max(0, targetTotalUnits.setScale(0, RoundingMode.CEILING).intValue() - currentPipeline);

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
