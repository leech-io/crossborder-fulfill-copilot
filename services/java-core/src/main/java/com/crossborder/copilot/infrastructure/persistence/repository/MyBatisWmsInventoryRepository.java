package com.crossborder.copilot.infrastructure.persistence.repository;

import com.crossborder.copilot.domain.model.InventoryItem;
import com.crossborder.copilot.domain.model.SkuFinancialHealth;
import com.crossborder.copilot.domain.repository.WmsInventoryRepository;
import com.crossborder.copilot.infrastructure.persistence.mapper.WmsMapper;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * DDD 基础设施层 · 基于 MyBatis-Plus 3.5.9 的 WMS 库存仓储实现（将查询结果装配为充血领域对象）。
 */
@Repository
public class MyBatisWmsInventoryRepository implements WmsInventoryRepository {

    private final WmsMapper wmsMapper;

    public MyBatisWmsInventoryRepository(WmsMapper wmsMapper) {
        this.wmsMapper = wmsMapper;
    }

    @Override
    public Optional<InventoryItem> findInventoryItem(String warehouseCode, String localSku) {
        return wmsMapper.findInventory(warehouseCode, localSku).map(InventoryItem::new);
    }

    @Override
    public Optional<SkuFinancialHealth> findSkuFinancialHealth(String localSku) {
        return wmsMapper.findSkuFinancialProfile(localSku).map(SkuFinancialHealth::new);
    }

    @Override
    public List<ReplenishmentRecommendation> findReplenishmentPlans() {
        return wmsMapper.findReplenishmentPlans();
    }
}
