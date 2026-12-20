package com.crossborder.copilot.domain.model;

import com.crossborder.copilot.interfaces.dto.FinDtos.SettlementEntry;
import com.crossborder.copilot.interfaces.dto.FinDtos.VarianceClaimItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * DDD 领域层 · 财务结算差异实体（JDK 21 不可变充血 record 模型）。
 *
 * <p>封装 T+14 账实差异的“可申诉口径判定”（剔除正常汇兑 FX_DIFF 与代扣增值税 IVA_TAX）与索赔动作建议。
 */
public record SettlementVariance(SettlementEntry entry) {

    public SettlementVariance {
        Objects.requireNonNull(entry, "settlement entry must not be null");
    }

    public BigDecimal varianceUsd() {
        return entry.varianceUsd().setScale(2, RoundingMode.HALF_UP);
    }

    public boolean isClaimable() {
        return !"FX_DIFF".equalsIgnoreCase(entry.feeType())
                && !"IVA_TAX".equalsIgnoreCase(entry.feeType());
    }

    public BigDecimal claimableAmountUsd() {
        return isClaimable() ? entry.varianceUsd().abs().setScale(2, RoundingMode.HALF_UP) : BigDecimal.ZERO;
    }

    public String recommendClaimAction() {
        return switch (entry.feeType()) {
            case "FBA_FEE" -> "提交 Seller Central Cubiscan 尺寸复测与差额索赔 Case（附外箱尺寸图与 FNSKU）";
            case "REFUND_COMMISSION" -> "提交退款佣金未返还申诉工单（按亚马逊 80% 退佣规则追回）";
            case "FX_DIFF", "IVA_TAX" -> "按结算日牌价与当地 IVA 税率归入汇兑/税务差异科目核销";
            default -> "转财务人工复核结算明细与原订单单据";
        };
    }

    public VarianceClaimItem toClaimItem() {
        return new VarianceClaimItem(
                entry.settlementId(),
                entry.transactionId(),
                entry.platform(),
                entry.marketplace(),
                entry.orderNo(),
                entry.localSku(),
                entry.feeType(),
                varianceUsd(),
                entry.varianceReason(),
                recommendClaimAction());
    }
}
