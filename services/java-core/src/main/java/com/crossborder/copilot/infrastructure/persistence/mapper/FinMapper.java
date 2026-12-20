package com.crossborder.copilot.infrastructure.persistence.mapper;

import com.crossborder.copilot.interfaces.dto.FinDtos.SettlementEntry;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface FinMapper {

    List<SettlementEntry> findOpenVariances();
}
