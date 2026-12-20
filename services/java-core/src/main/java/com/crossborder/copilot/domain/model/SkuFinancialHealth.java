package com.crossborder.copilot.domain.model;

import com.crossborder.copilot.interfaces.dto.WmsDtos.SkuFinancialProfile;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * DDD 领域层 · SKU 近 30 天财务健康度值对象（JDK 21 record Value Object）。
 *
 * <p>内聚“负毛利一票否决”红线规则：近 30 天净毛利 < 0% 或退货率 > 20%，自动触发补货阻断。
 */
public record SkuFinancialHealth(SkuFinancialProfile profile) {

    public static final BigDecimal MAX_HEALTHY_RETURN_RATE_PERCENT = new BigDecimal("20.00");

    public SkuFinancialHealth {
        Objects.requireNonNull(profile, "financial profile must not be null");
    }

    public static SkuFinancialHealth defaultHealthy(String localSku) {
        return new SkuFinancialHealth(new SkuFinancialProfile(
                localSku,
                new BigDecimal("15.00"),
                new BigDecimal("4.00"),
                new BigDecimal("12.00")));
    }

    public boolean isReplenishmentBlocked() {
        return profile.netMarginPercent().compareTo(BigDecimal.ZERO) < 0
                || profile.returnRatePercent().compareTo(MAX_HEALTHY_RETURN_RATE_PERCENT) > 0;
    }

    public BigDecimal estimateMonthlyProfitOrLossUsd(BigDecimal averageDailySales) {
        return profile.unitNetProfitUsd()
                .multiply(averageDailySales)
                .multiply(new BigDecimal("30"))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
