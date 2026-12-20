package com.crossborder.copilot.domain.model;

import com.crossborder.copilot.interfaces.dto.TmsDtos.CarrierRateRule;
import com.crossborder.copilot.interfaces.dto.TmsDtos.ChannelQuote;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * DDD 领域层 · 物流费率规则值对象（JDK 21 record Value Object）。
 *
 * <p>每条承运商费率自行计算超长附加费、偏远邮编附加费与总价，避免算账逻辑散落在应用服务中。
 */
public record CarrierRatePolicy(CarrierRateRule rule) {

    public CarrierRatePolicy {
        Objects.requireNonNull(rule, "carrier rate rule must not be null");
    }

    public ChannelQuote evaluateQuote(String destinationZip, BigDecimal longestSideCm, boolean recommended) {
        boolean oversize = longestSideCm.compareTo(rule.maxLengthCm()) > 0;
        BigDecimal oversizeFee = oversize ? rule.oversizeSurchargeUsd() : BigDecimal.ZERO;

        boolean remote = rule.remoteZipPrefix() != null
                && !rule.remoteZipPrefix().isBlank()
                && destinationZip != null
                && destinationZip.startsWith(rule.remoteZipPrefix());
        BigDecimal remoteFee = remote ? rule.remoteSurchargeUsd() : BigDecimal.ZERO;

        BigDecimal total = rule.baseFeeUsd().add(oversizeFee).add(remoteFee).setScale(2, RoundingMode.HALF_UP);

        StringBuilder explanation = new StringBuilder();
        explanation.append("基础运费 $").append(rule.baseFeeUsd().setScale(2, RoundingMode.HALF_UP));
        if (oversize) {
            explanation.append(" + 超长费(>")
                    .append(rule.maxLengthCm().stripTrailingZeros().toPlainString())
                    .append("cm) $")
                    .append(oversizeFee.setScale(2, RoundingMode.HALF_UP));
        } else {
            explanation.append("（单边≤")
                    .append(rule.maxLengthCm().stripTrailingZeros().toPlainString())
                    .append("cm 免超长费）");
        }
        if (remote) {
            explanation.append(" + 偏远邮编(")
                    .append(rule.remoteZipPrefix())
                    .append("xx) $")
                    .append(remoteFee.setScale(2, RoundingMode.HALF_UP));
        }
        explanation.append(" · 预计 ").append(rule.transitDays()).append(" 工作日达");

        return new ChannelQuote(
                rule.carrierCode(),
                rule.originWarehouseCode(),
                rule.baseFeeUsd().setScale(2, RoundingMode.HALF_UP),
                oversizeFee.setScale(2, RoundingMode.HALF_UP),
                remoteFee.setScale(2, RoundingMode.HALF_UP),
                total,
                rule.transitDays(),
                recommended,
                explanation.toString());
    }
}
