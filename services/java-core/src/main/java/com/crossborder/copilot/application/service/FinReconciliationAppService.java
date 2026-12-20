package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.FinDtos.ReconciliationSummaryResponse;

/**
 * DDD 应用层接口 · FIN T+14 财务结算账实对账汇总用例。
 */
public interface FinReconciliationAppService {

    ReconciliationSummaryResponse getReconciliationSummary();
}
