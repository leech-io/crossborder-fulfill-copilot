package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.UpstreamOrderPayload;
import java.time.Instant;

/**
 * DDD 应用层接口 · 上游多平台订单/结算同步编排用例。
 */
public interface PlatformConnectorAppService {

    MultiPlatformSyncResponse triggerSync(boolean simulateRateLimit);

    boolean shouldApplyUpstreamUpdate(Instant existingUpdatedAt, UpstreamOrderPayload incoming);

    MultiPlatformSyncResponse getLatestStatus();
}
