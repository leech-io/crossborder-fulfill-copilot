package com.crossborder.copilot.fin;

import com.crossborder.copilot.fin.FinDtos.ReconciliationSummaryResponse;
import com.crossborder.copilot.fin.FinDtos.SettlementEntry;
import com.crossborder.copilot.fin.FinDtos.VarianceClaimItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinReconciliationService {

    private final FinRepository finRepository;

    public FinReconciliationService(FinRepository finRepository) {
        this.finRepository = finRepository;
    }

    @Transactional(readOnly = true)
    public ReconciliationSummaryResponse getReconciliationSummary() {
        List<SettlementEntry> openEntries = finRepository.findOpenVariances();

        BigDecimal totalVariance = openEntries.stream()
                .map(SettlementEntry::varianceUsd)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalClaimable = openEntries.stream()
                .filter(e -> !"FX_DIFF".equalsIgnoreCase(e.feeType()) && !"IVA_TAX".equalsIgnoreCase(e.feeType()))
                .map(e -> e.varianceUsd().abs())
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        List<VarianceClaimItem> items = openEntries.stream()
                .map(e -> new VarianceClaimItem(
                        e.settlementId(),
                        e.transactionId(),
                        e.platform(),
                        e.marketplace(),
                        e.orderNo(),
                        e.localSku(),
                        e.feeType(),
                        e.varianceUsd().setScale(2, RoundingMode.HALF_UP),
                        e.varianceReason(),
                        recommendClaimAction(e)))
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
