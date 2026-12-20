package com.crossborder.copilot.service.adapter;

import com.crossborder.copilot.dto.ConnectorDtos.PlatformSyncResult;

/**
 * Strategy abstraction shielding OMS/FIN from upstream e-commerce platform API differences
 * (Amazon SP-API vs Mercado Libre vs TikTok Shop).
 */
public interface PlatformSyncAdapter {

    String platformName();

    PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit);
}
