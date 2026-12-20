package com.crossborder.copilot.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.crossborder.copilot.dto.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.dto.WmsDtos.SkuFinancialProfile;
import com.crossborder.copilot.mapper.WmsMapper;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WmsReplenishmentServiceImplTest {

    @Mock
    private WmsMapper wmsMapper;

    @InjectMocks
    private WmsReplenishmentServiceImpl service;

    @Test
    void calculateReplenishment_shouldBlockNegativeMarginHighReturnSku() {
        InventorySnapshot sofaPad = new InventorySnapshot(
                4L, 1L, "US_WEST_LA", "美西洛杉矶仓", "US", 32, 7, new BigDecimal("0.8500"),
                "SOFA-PAD-202", "防滑加厚沙发垫", "FURNITURE",
                52, 5, 0, new BigDecimal("16.00"), 46, 14,
                new BigDecimal("14.50"), new BigDecimal("0.0320"), 0);
        SkuFinancialProfile negativeMargin = new SkuFinancialProfile(
                "SOFA-PAD-202", new BigDecimal("-8.50"), new BigDecimal("28.00"), new BigDecimal("-3.20"));

        when(wmsMapper.findInventory("US_WEST_LA", "SOFA-PAD-202")).thenReturn(Optional.of(sofaPad));
        when(wmsMapper.findSkuFinancialProfile("SOFA-PAD-202")).thenReturn(Optional.of(negativeMargin));

        ReplenishmentRecommendation recommendation = service.calculateReplenishment(
                new ReplenishmentCalculationRequest("US_WEST_LA", "SOFA-PAD-202"));

        assertThat(recommendation.riskLevel()).isEqualTo("NEGATIVE_MARGIN_BLOCKED");
        assertThat(recommendation.status()).isEqualTo("BLOCKED");
        assertThat(recommendation.suggestedAirQuantity()).isZero();
        assertThat(recommendation.suggestedSeaQuantity()).isZero();
        assertThat(recommendation.rationale()).contains("负毛利").contains("28.00%");
    }

    @Test
    void calculateReplenishment_shouldComputeAirAndSeaQuantitiesForHealthyLowStockSku() {
        InventorySnapshot chair = new InventorySnapshot(
                1L, 1L, "US_WEST_LA", "美西洛杉矶仓", "US", 32, 7, new BigDecimal("0.8500"),
                "CHAIR-ERG-09", "人体工学办公椅", "FURNITURE",
                68, 8, 0, new BigDecimal("14.00"), 34, 14,
                new BigDecimal("72.00"), new BigDecimal("0.1450"), 0);
        SkuFinancialProfile healthyMargin = new SkuFinancialProfile(
                "CHAIR-ERG-09", new BigDecimal("24.20"), new BigDecimal("4.10"), new BigDecimal("35.00"));

        when(wmsMapper.findInventory("US_WEST_LA", "CHAIR-ERG-09")).thenReturn(Optional.of(chair));
        when(wmsMapper.findSkuFinancialProfile("CHAIR-ERG-09")).thenReturn(Optional.of(healthyMargin));

        ReplenishmentRecommendation recommendation = service.calculateReplenishment(
                new ReplenishmentCalculationRequest("US_WEST_LA", "CHAIR-ERG-09"));

        assertThat(recommendation.riskLevel()).isEqualTo("OUT_OF_STOCK_HIGH");
        assertThat(recommendation.daysOfSupply()).isEqualByComparingTo("4.86");
        assertThat(recommendation.suggestedAirQuantity()).isPositive();
        assertThat(recommendation.suggestedSeaQuantity()).isPositive();
        assertThat(recommendation.estimatedCostUsd()).isPositive();
    }

    @Test
    void calculateReplenishment_shouldIdentifyAgedInventoryAbove180Days() {
        InventorySnapshot lamp = new InventorySnapshot(
                13L, 2L, "US_EAST_NJ", "美东新泽西仓", "US", 38, 8, new BigDecimal("0.9200"),
                "LAMP-LED-PRO", "全光谱护眼台灯 Pro", "ELECTRONICS",
                430, 2, 0, new BigDecimal("0.40"), 214, 14,
                new BigDecimal("15.00"), new BigDecimal("0.0140"), 0);
        SkuFinancialProfile profile = new SkuFinancialProfile(
                "LAMP-LED-PRO", new BigDecimal("6.40"), new BigDecimal("3.20"), new BigDecimal("2.10"));

        when(wmsMapper.findInventory("US_EAST_NJ", "LAMP-LED-PRO")).thenReturn(Optional.of(lamp));
        when(wmsMapper.findSkuFinancialProfile("LAMP-LED-PRO")).thenReturn(Optional.of(profile));

        ReplenishmentRecommendation recommendation = service.calculateReplenishment(
                new ReplenishmentCalculationRequest("US_EAST_NJ", "LAMP-LED-PRO"));

        assertThat(recommendation.riskLevel()).isEqualTo("AGED");
        assertThat(recommendation.suggestedAirQuantity()).isZero();
        assertThat(recommendation.suggestedSeaQuantity()).isZero();
        assertThat(recommendation.rationale()).contains("214");
    }
}
