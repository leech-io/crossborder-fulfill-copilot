package com.crossborder.copilot.application.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.crossborder.copilot.domain.model.SettlementVariance;
import com.crossborder.copilot.domain.repository.FinSettlementRepository;
import com.crossborder.copilot.interfaces.dto.FinDtos.ReconciliationSummaryResponse;
import com.crossborder.copilot.interfaces.dto.FinDtos.SettlementEntry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FinReconciliationAppServiceImplTest {

    @Mock
    private FinSettlementRepository finSettlementRepository;

    @InjectMocks
    private FinReconciliationAppServiceImpl service;

    @Test
    void getReconciliationSummary_shouldAggregateOpenVariancesToExactMinus41280AndBuildClaims() {
        List<SettlementVariance> variances = List.of(
                new SettlementVariance(new SettlementEntry(1L, "STL-2026W49-US", "TX-1", "AMAZON", "US", "AMZ-89302", "SOFA-PAD-202",
                        "FBA_FEE", "USD", new BigDecimal("-418.40"), BigDecimal.ONE, new BigDecimal("-418.40"),
                        new BigDecimal("-120.00"), new BigDecimal("-298.40"), "VARIANCE_OPEN", "Cubiscan 误测尺寸", Instant.now())),
                new SettlementVariance(new SettlementEntry(2L, "STL-2026W49-US", "TX-2", "AMAZON", "US", "AMZ-89104", "CHAIR-ERG-09",
                        "REFUND_COMMISSION", "USD", new BigDecimal("-86.20"), BigDecimal.ONE, new BigDecimal("-86.20"),
                        BigDecimal.ZERO, new BigDecimal("-86.20"), "VARIANCE_OPEN", "退款佣金未返还", Instant.now())),
                new SettlementVariance(new SettlementEntry(3L, "STL-2026W49-MX", "TX-3", "MERCADO_LIBRE", "MX", "ML-88102", "EARBUD-ANC-X1",
                        "FX_DIFF", "MXN", new BigDecimal("-564.00"), new BigDecimal("0.050000"), new BigDecimal("-28.20"),
                        BigDecimal.ZERO, new BigDecimal("-28.20"), "VARIANCE_OPEN", "MXN 汇率及 IVA 差异", Instant.now())));

        when(finSettlementRepository.findOpenVariances()).thenReturn(variances);

        ReconciliationSummaryResponse response = service.getReconciliationSummary();

        assertThat(response.openVarianceCount()).isEqualTo(3);
        assertThat(response.totalOpenVarianceUsd()).isEqualByComparingTo("-412.80");
        assertThat(response.totalClaimableUsd()).isEqualByComparingTo("384.60");
        assertThat(response.variances()).hasSize(3);
        assertThat(response.variances().getFirst().recommendedAction()).contains("Cubiscan");
    }
}
