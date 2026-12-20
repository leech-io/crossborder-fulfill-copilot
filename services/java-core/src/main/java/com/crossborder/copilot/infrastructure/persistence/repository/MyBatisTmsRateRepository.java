package com.crossborder.copilot.infrastructure.persistence.repository;

import com.crossborder.copilot.domain.repository.TmsRateRepository;
import com.crossborder.copilot.infrastructure.persistence.mapper.TmsMapper;
import com.crossborder.copilot.interfaces.dto.TmsDtos.CarrierRateRule;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * DDD 基础设施层 · 基于 MyBatis-Plus 3.5.9 的 TMS 运费费率仓储实现。
 */
@Repository
public class MyBatisTmsRateRepository implements TmsRateRepository {

    private final TmsMapper tmsMapper;

    public MyBatisTmsRateRepository(TmsMapper tmsMapper) {
        this.tmsMapper = tmsMapper;
    }

    @Override
    public List<CarrierRateRule> findRates(
            String originWarehouseCode, String destinationZone, BigDecimal weightKg) {
        return tmsMapper.findRates(originWarehouseCode, destinationZone, weightKg);
    }
}
