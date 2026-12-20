package com.crossborder.copilot.service.impl;

import com.crossborder.copilot.dto.FinDtos.ReconciliationSummaryResponse;
import com.crossborder.copilot.dto.FinDtos.SettlementEntry;
import com.crossborder.copilot.dto.FinDtos.VarianceClaimItem;
import com.crossborder.copilot.mapper.FinMapper;
import com.crossborder.copilot.service.FinReconciliationService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinReconciliationServiceImpl implements FinReconciliationService {

    private final FinMapper finMapper;

    public FinReconciliationServiceImpl(FinMapper finMapper) {
        this.finMapper = finMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public ReconciliationSummaryResponse getReconciliationSummary() {
        List<SettlementEntry> openEntries = finMapper.findOpenVariances();

        BigDecimal totalVariance = openEntries.stream()
                .map(SettlementEntry::varianceUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalClaimable = openEntries.stream()
                .filter(entry -> !"FX_DIFF".equalsIgnoreCase(entry.feeType())
                        && !"IVA_TAX".equalsIgnoreCase(entry.feeType()))
                .map(entry -> entry.varianceUsd().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<VarianceClaimItem> items = openEntries.stream()
                .map(entry -> new VarianceClaimItem(
                        entry.settlementId(),
                        entry.transactionId(),
                        entry.platform(),
                        entry.marketplace(),
                        entry.orderNo(),
                        entry.localSku(),
                        entry.feeType(),
                        entry.varianceUsd().setScale(2, RoundingMode.HALF_UP),
                        entry.varianceReason(),
                        recommendClaimAction(entry)))
                .toList();

        return new ReconciliationSummaryResponse(
                items.size(),
                totalVariance,
                totalClaimable,
                List.copyOf(items));
    }

    private String recommendClaimAction(SettlementEntry entry) {
        return switch (entry.feeType()) {
            case "FBA_FEE" -> "提交 Seller Central Cubiscan 尺寸复测与差额索赔 Case（附外箱尺寸图与 FNSKU）";
            case "REFUND_COMMISSION" -> "提交退款佣金未返还申诉工单（按亚马逊 80% 退佣规则追回）";
            case "FX_DIFF", "IVA_TAX" -> "按结算日牌价与当地 IVA 税率归入汇兑/税务差异科目核销";
            default -> "转财务人工复核结算明细与原订单单据";
        };
    }
}
