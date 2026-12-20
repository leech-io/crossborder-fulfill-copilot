package com.crossborder.copilot.fin;

import com.crossborder.copilot.fin.FinDtos.SettlementEntry;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface FinMapper {

    List<SettlementEntry> findOpenVariances();
}
