package com.crossborder.copilot.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.crossborder.copilot.dto.TmsDtos.CarrierRateRule;
import com.crossborder.copilot.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateResponse;
import com.crossborder.copilot.mapper.TmsMapper;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TmsRateEngineServiceImplTest {

    @Mock
    private TmsMapper tmsMapper;

    @InjectMocks
    private TmsRateEngineServiceImpl service;

    @Test
    void compareChannels_shouldDetectUpsOversizeAndRemoteSurchargeAndRecommendFedExSaving2630() {
        List<CarrierRateRule> rules = List.of(
                new CarrierRateRule(1L, "UPS_GROUND", "US_WEST_LA", "US_REMOTE_AK",
                        new BigDecimal("10.000"), new BigDecimal("30.000"), new BigDecimal("20.00"),
                        new BigDecimal("122.00"), new BigDecimal("24.00"), "997", new BigDecimal("24.50"), 4),
                new CarrierRateRule(2L, "FEDEX_HOME", "US_WEST_LA", "US_REMOTE_AK",
                        new BigDecimal("10.000"), new BigDecimal("30.000"), new BigDecimal("42.20"),
                        new BigDecimal("132.00"), new BigDecimal("18.00"), null, BigDecimal.ZERO, 4),
                new CarrierRateRule(3L, "USPS_GROUND", "US_WEST_LA", "US_REMOTE_AK",
                        new BigDecimal("10.000"), new BigDecimal("30.000"), new BigDecimal("41.80"),
                        new BigDecimal("105.00"), new BigDecimal("18.00"), null, BigDecimal.ZERO, 5));

        when(tmsMapper.findRates(eq("US_WEST_LA"), eq("US_REMOTE_AK"), any())).thenReturn(rules);

        RateCompareRequest request = new RateCompareRequest(
                "US_WEST_LA", "US_REMOTE_AK", "99701",
                new BigDecimal("18.500"), new BigDecimal("128.00"), "UPS_GROUND");

        RateCompareResponse response = service.compareChannels(request);

        assertThat(response.currentFeeUsd()).isEqualByComparingTo("68.50");
        assertThat(response.recommendedChannel().carrierCode()).isEqualTo("FEDEX_HOME");
        assertThat(response.recommendedChannel().totalFeeUsd()).isEqualByComparingTo("42.20");
        assertThat(response.estimatedSavingUsd()).isEqualByComparingTo("26.30");
        assertThat(response.savingPercent()).isEqualByComparingTo("38.39");
        assertThat(response.quotes()).hasSize(3);
    }

    @Test
    void compareSplitVsConsolidate_shouldRecommendConsolidatedEastWarehouseSaving1480() {
        when(tmsMapper.findRates("US_WEST_LA", "US_WEST", new BigDecimal("11.000")))
                .thenReturn(List.of(new CarrierRateRule(4L, "UPS_GROUND", "US_WEST_LA", "US_WEST",
                        BigDecimal.ZERO, new BigDecimal("15.000"), new BigDecimal("16.50"),
                        new BigDecimal("122.00"), new BigDecimal("24.00"), null, BigDecimal.ZERO, 2)));
        when(tmsMapper.findRates("US_EAST_NJ", "US_WEST", new BigDecimal("14.000")))
                .thenReturn(List.of(new CarrierRateRule(5L, "UPS_GROUND", "US_EAST_NJ", "US_WEST",
                        BigDecimal.ZERO, new BigDecimal("15.000"), new BigDecimal("29.80"),
                        new BigDecimal("122.00"), new BigDecimal("24.00"), null, BigDecimal.ZERO, 4)));
        when(tmsMapper.findRates("US_EAST_NJ", "US_WEST", new BigDecimal("25.000")))
                .thenReturn(List.of(new CarrierRateRule(6L, "UPS_GROUND", "US_EAST_NJ", "US_WEST",
                        new BigDecimal("15.001"), new BigDecimal("35.000"), new BigDecimal("31.50"),
                        new BigDecimal("122.00"), new BigDecimal("24.00"), null, BigDecimal.ZERO, 4)));

        SplitVsConsolidateRequest request = new SplitVsConsolidateRequest(
                "US_WEST_LA", "US_EAST_NJ", "US_WEST", "90015",
                new BigDecimal("11.000"), new BigDecimal("14.000"), new BigDecimal("78.00"));

        SplitVsConsolidateResponse response = service.compareSplitVsConsolidate(request);

        assertThat(response.splitTotalFeeUsd()).isEqualByComparingTo("46.30");
        assertThat(response.consolidatedTotalFeeUsd()).isEqualByComparingTo("31.50");
        assertThat(response.recommendedStrategy()).isEqualTo("CONSOLIDATE_REROUTE");
        assertThat(response.recommendedWarehouseCode()).isEqualTo("US_EAST_NJ");
        assertThat(response.estimatedSavingUsd()).isEqualByComparingTo("14.80");
    }
}
