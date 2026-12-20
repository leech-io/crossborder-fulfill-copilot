package com.crossborder.copilot.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.crossborder.copilot.domain.model.InventoryItem;
import com.crossborder.copilot.domain.model.SkuFinancialHealth;
import com.crossborder.copilot.interfaces.dto.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.interfaces.dto.WmsDtos.SkuFinancialProfile;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * 纯领域服务单元测试（零 Spring、零 Mockito、零数据库依赖，展示 DDD 充血模型与领域服务的可测试性优势）。
 */
class ReplenishmentDomainServiceTest {

    private final ReplenishmentDomainService domainService = new ReplenishmentDomainService();

    @Test
    void evaluate_shouldBlockNegativeMarginHighReturnSku() {
        InventoryItem sofaPad = new InventoryItem(new InventorySnapshot(
                4L, 1L, "US_WEST_LA", "美西洛杉矶仓", "US", 32, 7, new BigDecimal("0.8500"),
                "SOFA-PAD-202", "防滑加厚沙发垫", "FURNITURE",
                52, 5, 0, new BigDecimal("16.00"), 46, 14,
                new BigDecimal("14.50"), new BigDecimal("0.0320"), 0));
        SkuFinancialHealth negativeMargin = new SkuFinancialHealth(new SkuFinancialProfile(
                "SOFA-PAD-202", new BigDecimal("-8.50"), new BigDecimal("28.00"), new BigDecimal("-3.20")));

        ReplenishmentRecommendation recommendation = domainService.evaluate(sofaPad, negativeMargin);

        assertThat(recommendation.riskLevel()).isEqualTo("NEGATIVE_MARGIN_BLOCKED");
        assertThat(recommendation.status()).isEqualTo("BLOCKED");
        assertThat(recommendation.suggestedAirQuantity()).isZero();
        assertThat(recommendation.suggestedSeaQuantity()).isZero();
        assertThat(recommendation.rationale()).contains("负毛利").contains("28.00%");
    }

    @Test
    void evaluate_shouldComputeAirAndSeaQuantitiesForHealthyLowStockSku() {
        InventoryItem chair = new InventoryItem(new InventorySnapshot(
                1L, 1L, "US_WEST_LA", "美西洛杉矶仓", "US", 32, 7, new BigDecimal("0.8500"),
                "CHAIR-ERG-09", "人体工学办公椅", "FURNITURE",
                68, 8, 0, new BigDecimal("14.00"), 34, 14,
                new BigDecimal("72.00"), new BigDecimal("0.1450"), 0));
        SkuFinancialHealth healthyMargin = new SkuFinancialHealth(new SkuFinancialProfile(
                "CHAIR-ERG-09", new BigDecimal("24.20"), new BigDecimal("4.10"), new BigDecimal("35.00")));

        ReplenishmentRecommendation recommendation = domainService.evaluate(chair, healthyMargin);

        assertThat(recommendation.riskLevel()).isEqualTo("OUT_OF_STOCK_HIGH");
        assertThat(recommendation.daysOfSupply()).isEqualByComparingTo("4.86");
        assertThat(recommendation.suggestedAirQuantity()).isPositive();
        assertThat(recommendation.suggestedSeaQuantity()).isPositive();
        assertThat(recommendation.estimatedCostUsd()).isPositive();
    }

    @Test
    void evaluate_shouldIdentifyAgedInventoryAbove180Days() {
        InventoryItem lamp = new InventoryItem(new InventorySnapshot(
                13L, 2L, "US_EAST_NJ", "美东新泽西仓", "US", 38, 8, new BigDecimal("0.9200"),
                "LAMP-LED-PRO", "全光谱护眼台灯 Pro", "ELECTRONICS",
                430, 2, 0, new BigDecimal("0.40"), 214, 14,
                new BigDecimal("15.00"), new BigDecimal("0.0140"), 0));
        SkuFinancialHealth healthyProfile = new SkuFinancialHealth(new SkuFinancialProfile(
                "LAMP-LED-PRO", new BigDecimal("6.40"), new BigDecimal("3.20"), new BigDecimal("2.10")));

        ReplenishmentRecommendation recommendation = domainService.evaluate(lamp, healthyProfile);

        assertThat(recommendation.riskLevel()).isEqualTo("AGED");
        assertThat(recommendation.suggestedAirQuantity()).isZero();
        assertThat(recommendation.suggestedSeaQuantity()).isZero();
        assertThat(recommendation.rationale()).contains("214");
    }
}
