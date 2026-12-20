package com.crossborder.copilot.domain.repository;

import com.crossborder.copilot.interfaces.dto.TmsDtos.CarrierRateRule;
import java.math.BigDecimal;
import java.util.List;

/**
 * DDD 领域仓储接口 · TMS 承运商费率与附加费规则仓储。
 */
public interface TmsRateRepository {

    List<CarrierRateRule> findRates(String originWarehouseCode, String destinationZone, BigDecimal weightKg);
}
