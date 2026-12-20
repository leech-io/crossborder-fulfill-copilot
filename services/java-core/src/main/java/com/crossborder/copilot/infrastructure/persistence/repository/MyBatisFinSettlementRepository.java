package com.crossborder.copilot.infrastructure.persistence.repository;

import com.crossborder.copilot.domain.model.SettlementVariance;
import com.crossborder.copilot.domain.repository.FinSettlementRepository;
import com.crossborder.copilot.infrastructure.persistence.mapper.FinMapper;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * DDD 基础设施层 · 基于 MyBatis-Plus 3.5.9 的 FIN 财务差异仓储实现。
 */
@Repository
public class MyBatisFinSettlementRepository implements FinSettlementRepository {

    private final FinMapper finMapper;

    public MyBatisFinSettlementRepository(FinMapper finMapper) {
        this.finMapper = finMapper;
    }

    @Override
    public List<SettlementVariance> findOpenVariances() {
        return finMapper.findOpenVariances().stream()
                .map(SettlementVariance::new)
                .toList();
    }
}
