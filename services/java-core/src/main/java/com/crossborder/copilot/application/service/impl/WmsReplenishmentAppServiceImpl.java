package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.WmsReplenishmentAppService;
import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.domain.model.InventoryItem;
import com.crossborder.copilot.domain.model.SkuFinancialHealth;
import com.crossborder.copilot.domain.repository.WmsInventoryRepository;
import com.crossborder.copilot.domain.service.ReplenishmentDomainService;
import com.crossborder.copilot.interfaces.dto.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用层实现 · WMS 库存风险雷达与补货计算编排（核心公式委托给纯领域服务 ReplenishmentDomainService）。
 */
@Service
public class WmsReplenishmentAppServiceImpl implements WmsReplenishmentAppService {

    private static final Logger log = LoggerFactory.getLogger(WmsReplenishmentAppServiceImpl.class);

    private final WmsInventoryRepository wmsInventoryRepository;
    private final ReplenishmentDomainService replenishmentDomainService;

    public WmsReplenishmentAppServiceImpl(
            WmsInventoryRepository wmsInventoryRepository,
            ReplenishmentDomainService replenishmentDomainService) {
        this.wmsInventoryRepository = wmsInventoryRepository;
        this.replenishmentDomainService = replenishmentDomainService;
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryRadarResponse getInventoryRadar() {
        List<ReplenishmentRecommendation> plans = wmsInventoryRepository.findReplenishmentPlans();
        int highRiskOutOfStockCount = (int) plans.stream()
                .filter(plan -> ReplenishmentDomainService.RISK_OUT_OF_STOCK_HIGH.equals(plan.riskLevel()))
                .count();
        int negativeMarginBlockedCount = (int) plans.stream()
                .filter(plan -> ReplenishmentDomainService.RISK_NEGATIVE_MARGIN_BLOCKED.equals(plan.riskLevel()))
                .count();
        int agedInventoryCount = (int) plans.stream()
                .filter(plan -> ReplenishmentDomainService.RISK_AGED.equals(plan.riskLevel()))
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
        InventoryItem item = wmsInventoryRepository.findInventoryItem(request.warehouseCode(), request.localSku())
                .orElseThrow(() -> DomainException.notFound(
                        "Inventory not found: warehouse=" + request.warehouseCode() + ", sku=" + request.localSku()));

        SkuFinancialHealth financialHealth = wmsInventoryRepository.findSkuFinancialHealth(request.localSku())
                .orElseGet(() -> SkuFinancialHealth.defaultHealthy(request.localSku()));

        ReplenishmentRecommendation recommendation = replenishmentDomainService.evaluate(item, financialHealth);
        if (ReplenishmentDomainService.RISK_NEGATIVE_MARGIN_BLOCKED.equals(recommendation.riskLevel())) {
            log.warn("replenishment_blocked_negative_margin warehouse={} sku={} margin={}% returnRate={}%",
                    recommendation.warehouseCode(), recommendation.localSku(),
                    recommendation.netMarginPercent(), recommendation.returnRatePercent());
        }
        return recommendation;
    }
}
