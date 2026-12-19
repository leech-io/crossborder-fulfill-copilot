package com.crossborder.copilot.wms;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.wms.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.wms.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.wms.WmsDtos.ReplenishmentCalcRequest;
import com.crossborder.copilot.wms.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.wms.WmsDtos.SkuFinancialProfile;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WmsReplenishmentService {

    private static final Logger log = LoggerFactory.getLogger(WmsReplenishmentService.class);
    private static final BigDecimal MAX_HEALTHY_RETURN_RATE_PCT = new BigDecimal("20.00");
    private static final int OVERAGED_THRESHOLD_DAYS = 180;
    private static final BigDecimal AIR_FREIGHT_SURCHARGE_PER_UNIT = new BigDecimal("8.50");

    private final WmsRepository wmsRepository;

    public WmsReplenishmentService(WmsRepository wmsRepository) {
        this.wmsRepository = wmsRepository;
    }

    @Transactional(readOnly = true)
    public InventoryRadarResponse getInventoryRadar() {
        List<ReplenishmentRecommendation> plans = wmsRepository.findReplenishmentPlans();
        int stockoutCount = (int) plans.stream().filter(p -> "STOCKOUT_HIGH".equals(p.riskLevel())).count();
        int negMarginCount = (int) plans.stream().filter(p -> "NEGATIVE_MARGIN_BLOCKED".equals(p.riskLevel())).count();
        int overagedCount = (int) plans.stream().filter(p -> "OVERAGED".equals(p.riskLevel())).count();
        BigDecimal nextMonthStorage = new BigDecimal("1240.00");

        return new InventoryRadarResponse(
                stockoutCount,
                negMarginCount,
                overagedCount,
                nextMonthStorage,
                List.copyOf(plans));
    }

    @Transactional(readOnly = true)
    public ReplenishmentRecommendation calculateReplenishment(ReplenishmentCalcRequest request) {
        InventorySnapshot inv = wmsRepository.findInventory(request.warehouseCode(), request.localSku())
                .orElseThrow(() -> DomainException.notFound(
                        "Inventory not found: warehouse=" + request.warehouseCode() + ", sku=" + request.localSku()));

        SkuFinancialProfile finance = wmsRepository.findSkuFinancialProfile(request.localSku())
                .orElse(new SkuFinancialProfile(request.localSku(), new BigDecimal("15.00"), new BigDecimal("4.00"), new BigDecimal("12.00")));

        BigDecimal daysOfSupply = inv.avgDailySales().compareTo(BigDecimal.ZERO) > 0
                ? BigDecimal.valueOf(inv.availableQty()).divide(inv.avgDailySales(), 2, RoundingMode.HALF_UP)
                : new BigDecimal("999.00");

        // Guardrail 1: Block replenishment if verified 30-day net margin < 0 or return rate > 20%
        if (finance.netMarginPct().compareTo(BigDecimal.ZERO) < 0
                || finance.returnRatePct().compareTo(MAX_HEALTHY_RETURN_RATE_PCT) > 0) {
            BigDecimal estMonthlyLoss = finance.unitNetProfitUsd()
                    .multiply(inv.avgDailySales())
                    .multiply(new BigDecimal("30"))
                    .setScale(2, RoundingMode.HALF_UP);
            String rationale = String.format(
                    "财务净毛利体检未通过（负毛利 %.2f%%，近30天退货率 %.2f%%，单件净亏 $%s），系统自动阻断盲目补货并建议核查 FBA 费用与质量问题",
                    finance.netMarginPct(), finance.returnRatePct(), finance.unitNetProfitUsd().abs());
            log.warn("replenishment_blocked_negative_margin wh={} sku={} margin={}% returnRate={}%",
                    inv.warehouseCode(), inv.localSku(), finance.netMarginPct(), finance.returnRatePct());
            return new ReplenishmentRecommendation(
                    inv.warehouseCode(), inv.warehouseName(), inv.localSku(), inv.skuName(),
                    "NEGATIVE_MARGIN_BLOCKED", daysOfSupply, finance.netMarginPct(), finance.returnRatePct(),
                    inv.availableQty(), inv.avgDailySales(), inv.ageDays(),
                    0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), estMonthlyLoss, rationale, "BLOCKED");
        }

        // Guardrail 2: Aged inventory (> 180 days) -> liquidation/transfer instead of replenishment
        if (inv.ageDays() > OVERAGED_THRESHOLD_DAYS) {
            BigDecimal monthlyStorage = inv.unitCbm()
                    .multiply(BigDecimal.valueOf(inv.availableQty()))
                    .multiply(inv.dailyStorageRateCbm())
                    .multiply(new BigDecimal("30"))
                    .multiply(new BigDecimal("3.5"))
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal estLiquidationNet = inv.unitCostUsd()
                    .multiply(BigDecimal.valueOf(inv.availableQty()))
                    .multiply(new BigDecimal("0.60"))
                    .setScale(2, RoundingMode.HALF_UP);
            String rationale = String.format(
                    "库龄已达 %d 天（超 180 天超龄红线），下月预计长期仓储费约 $%s；禁止补货，建议站内促销清仓或跨仓调拨，预计净回款 $%s",
                    inv.ageDays(), monthlyStorage, estLiquidationNet);
            return new ReplenishmentRecommendation(
                    inv.warehouseCode(), inv.warehouseName(), inv.localSku(), inv.skuName(),
                    "OVERAGED", daysOfSupply, finance.netMarginPct(), finance.returnRatePct(),
                    inv.availableQty(), inv.avgDailySales(), inv.ageDays(),
                    0, 0, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), estLiquidationNet, rationale, "PENDING");
        }

        // Deterministic sea + air replenishment formula
        int coverageTargetDays = inv.seaLeadDays() + inv.safetyStockDays();
        BigDecimal targetTotalUnits = inv.avgDailySales().multiply(BigDecimal.valueOf(coverageTargetDays));
        int currentPipeline = inv.availableQty() + inv.inTransitQty();
        int netShortfall = Math.max(0, targetTotalUnits.setScale(0, RoundingMode.CEILING).intValue() - currentPipeline);

        boolean highStockoutRisk = daysOfSupply.compareTo(BigDecimal.valueOf(inv.safetyStockDays())) < 0
                || daysOfSupply.compareTo(BigDecimal.valueOf(inv.seaLeadDays() / 2)) < 0;

        int airBridgeDays = Math.max(0, inv.airLeadDays() + 7 - daysOfSupply.intValue());
        int suggestedAirQty = highStockoutRisk
                ? Math.min(netShortfall, Math.max(30, inv.avgDailySales().multiply(BigDecimal.valueOf(airBridgeDays)).setScale(0, RoundingMode.CEILING).intValue()))
                : 0;
        int suggestedSeaQty = Math.max(0, netShortfall - suggestedAirQty);

        BigDecimal estCost = inv.unitCostUsd().multiply(BigDecimal.valueOf(suggestedAirQty + suggestedSeaQty))
                .add(AIR_FREIGHT_SURCHARGE_PER_UNIT.multiply(BigDecimal.valueOf(suggestedAirQty)))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal estGrossSaving = finance.unitNetProfitUsd()
                .multiply(BigDecimal.valueOf(suggestedAirQty))
                .setScale(2, RoundingMode.HALF_UP);

        String riskLevel = highStockoutRisk ? "STOCKOUT_HIGH" : "HEALTHY";
        String rationale = highStockoutRisk
                ? String.format("可售仅 %.2f 天（财务净毛利 +%.2f%% 健康），建议空运应急 %d 件衔接海运 %d 天头程 + 海运常规补货 %d 件",
                daysOfSupply, finance.netMarginPct(), suggestedAirQty, inv.seaLeadDays(), suggestedSeaQty)
                : String.format("库存周转健康（可售 %.2f 天，净毛利 +%.2f%%），无需空运，按海运常规补货 %d 件即可",
                daysOfSupply, finance.netMarginPct(), suggestedSeaQty);

        return new ReplenishmentRecommendation(
                inv.warehouseCode(), inv.warehouseName(), inv.localSku(), inv.skuName(),
                riskLevel, daysOfSupply, finance.netMarginPct(), finance.returnRatePct(),
                inv.availableQty(), inv.avgDailySales(), inv.ageDays(),
                suggestedAirQty, suggestedSeaQty, estCost, estGrossSaving, rationale,
                highStockoutRisk ? "PENDING" : "APPROVED");
    }
}
