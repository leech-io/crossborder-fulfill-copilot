package com.crossborder.copilot.service;

import com.crossborder.copilot.dto.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.dto.ConnectorDtos.UpstreamOrderPayload;
import java.time.Instant;

public interface PlatformConnectorService {

    MultiPlatformSyncResponse triggerSync(boolean simulateRateLimit);

    boolean shouldApplyUpstreamUpdate(Instant existingUpdatedAt, UpstreamOrderPayload incoming);

    MultiPlatformSyncResponse getLatestStatus();
}
