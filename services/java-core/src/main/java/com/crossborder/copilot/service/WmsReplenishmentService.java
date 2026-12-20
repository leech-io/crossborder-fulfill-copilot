package com.crossborder.copilot.service;

import com.crossborder.copilot.dto.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentRecommendation;

public interface WmsReplenishmentService {

    InventoryRadarResponse getInventoryRadar();

    ReplenishmentRecommendation calculateReplenishment(ReplenishmentCalculationRequest request);
}
