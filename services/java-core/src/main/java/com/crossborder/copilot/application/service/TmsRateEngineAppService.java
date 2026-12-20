package com.crossborder.copilot.application.service;

import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateResponse;

/**
 * DDD 应用层接口 · TMS 尾程渠道比价与拆合单编排用例。
 */
public interface TmsRateEngineAppService {

    RateCompareResponse compareChannels(RateCompareRequest request);

    SplitVsConsolidateResponse compareSplitVsConsolidate(SplitVsConsolidateRequest request);
}
