package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.FinReconciliationAppService;
import com.crossborder.copilot.domain.model.SettlementVariance;
import com.crossborder.copilot.domain.repository.FinSettlementRepository;
import com.crossborder.copilot.interfaces.dto.FinDtos.ReconciliationSummaryResponse;
import com.crossborder.copilot.interfaces.dto.FinDtos.VarianceClaimItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用层实现 · FIN T+14 财务结算账实对账编排（可申诉口径与索赔动作内聚在 SettlementVariance 领域实体中）。
 */
@Service
public class FinReconciliationAppServiceImpl implements FinReconciliationAppService {

    private final FinSettlementRepository finSettlementRepository;

    public FinReconciliationAppServiceImpl(FinSettlementRepository finSettlementRepository) {
        this.finSettlementRepository = finSettlementRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public ReconciliationSummaryResponse getReconciliationSummary() {
        List<SettlementVariance> openVariances = finSettlementRepository.findOpenVariances();

        BigDecimal totalVariance = openVariances.stream()
                .map(SettlementVariance::varianceUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalClaimable = openVariances.stream()
                .map(SettlementVariance::claimableAmountUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<VarianceClaimItem> items = openVariances.stream()
                .map(SettlementVariance::toClaimItem)
                .toList();

        return new ReconciliationSummaryResponse(
                items.size(),
                totalVariance,
                totalClaimable,
                List.copyOf(items));
    }
}
