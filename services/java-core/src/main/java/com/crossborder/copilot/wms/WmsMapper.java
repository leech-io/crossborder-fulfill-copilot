package com.crossborder.copilot.wms;

import com.crossborder.copilot.wms.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.wms.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.wms.WmsDtos.SkuFinancialProfile;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface WmsMapper {

    Optional<InventorySnapshot> findInventory(
            @Param("warehouseCode") String warehouseCode,
            @Param("localSku") String localSku);

    List<InventorySnapshot> findAllInventory();

    Optional<SkuFinancialProfile> findSkuFinancialProfile(@Param("localSku") String localSku);

    List<ReplenishmentRecommendation> findReplenishmentPlans();
}
