package com.crossborder.copilot.domain.repository;

import com.crossborder.copilot.domain.model.SettlementVariance;
import java.util.List;

/**
 * DDD 领域仓储接口 · FIN T+14 财务结算差异仓储。
 */
public interface FinSettlementRepository {

    List<SettlementVariance> findOpenVariances();
}
