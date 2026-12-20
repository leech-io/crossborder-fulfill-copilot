package com.crossborder.copilot.domain.repository;

import com.crossborder.copilot.domain.model.InventoryItem;
import com.crossborder.copilot.domain.model.SkuFinancialHealth;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;
import java.util.List;
import java.util.Optional;

/**
 * DDD 领域仓储接口 · WMS 海外仓库存与财务毛利体检仓储。
 */
public interface WmsInventoryRepository {

    Optional<InventoryItem> findInventoryItem(String warehouseCode, String localSku);

    Optional<SkuFinancialHealth> findSkuFinancialHealth(String localSku);

    List<ReplenishmentRecommendation> findReplenishmentPlans();
}
