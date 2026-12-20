package com.crossborder.copilot.domain.repository;

import com.crossborder.copilot.interfaces.dto.ConnectorDtos.PlatformSyncResult;

/**
 * DDD 领域端口接口 · 上游跨境平台同步适配器策略端口（Amazon / Mercado Libre / TikTok Shop）。
 */
public interface PlatformSyncAdapter {

    String platformName();

    PlatformSyncResult syncOrdersAndSettlements(boolean simulateRateLimit);
}
