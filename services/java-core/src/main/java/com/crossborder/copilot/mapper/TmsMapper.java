package com.crossborder.copilot.mapper;

import com.crossborder.copilot.dto.TmsDtos.CarrierRateRule;
import java.math.BigDecimal;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TmsMapper {

    List<CarrierRateRule> findRates(
            @Param("originWarehouseCode") String originWarehouseCode,
            @Param("destinationZone") String destinationZone,
            @Param("weightKg") BigDecimal weightKg);
}
