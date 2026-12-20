package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderResponse;

/**
 * DDD 应用层接口 · OMS 订单改仓/换物流事务编排用例（协调排序分布式锁 + 幂等校验 + 乐观锁落库）。
 */
public interface OmsRerouteAppService {

    RerouteOrderResponse rerouteOrder(String orderNo, RerouteOrderRequest request);
}
