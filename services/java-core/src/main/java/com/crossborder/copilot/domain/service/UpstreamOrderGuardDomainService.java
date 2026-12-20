package com.crossborder.copilot.domain.service;

import com.crossborder.copilot.interfaces.dto.ConnectorDtos.UpstreamOrderPayload;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * DDD 领域服务 · 上游多平台订单同步防护规则（零 Spring / MyBatis 依赖）。
 *
 * <p>防住跨境 ERP 两大真实工程坑：
 * 1. Amazon Pending 订单未释放收件邮编前禁止进入派仓算运费流程；
 * 2. 携带较早 platform_updated_at 的乱序回调严禁覆盖较新状态。
 */
public class UpstreamOrderGuardDomainService {

    public boolean shouldApplyUpstreamUpdate(Instant existingUpdatedAt, UpstreamOrderPayload incoming) {
        if (incoming == null || incoming.platformUpdatedAt() == null) {
            return false;
        }
        if ("Pending".equalsIgnoreCase(incoming.orderStatus())
                && (incoming.destinationZip() == null || incoming.destinationZip().isBlank())) {
            return false;
        }
        return existingUpdatedAt == null || incoming.platformUpdatedAt().isAfter(existingUpdatedAt);
    }

    public BigDecimal calculateMappingCoveragePercent(int totalMappings, int mappedCount) {
        if (totalMappings <= 0) {
            return new BigDecimal("100.0");
        }
        return BigDecimal.valueOf(mappedCount)
                .multiply(new BigDecimal("100"))
                .divide(BigDecimal.valueOf(totalMappings), 1, RoundingMode.HALF_UP);
    }
}
