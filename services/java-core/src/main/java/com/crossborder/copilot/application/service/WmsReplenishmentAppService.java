package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;

/**
 * DDD 应用层接口 · WMS 库存风险雷达与海空补货编排用例。
 */
public interface WmsReplenishmentAppService {

    InventoryRadarResponse getInventoryRadar();

    ReplenishmentRecommendation calculateReplenishment(ReplenishmentCalculationRequest request);
}
