package com.crossborder.copilot.mapper;

import com.crossborder.copilot.dto.FinDtos.SettlementEntry;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface FinMapper {

    List<SettlementEntry> findOpenVariances();
}
