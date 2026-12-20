package com.crossborder.copilot.service;

import com.crossborder.copilot.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateResponse;

public interface TmsRateEngineService {

    RateCompareResponse compareChannels(RateCompareRequest request);

    SplitVsConsolidateResponse compareSplitVsConsolidate(SplitVsConsolidateRequest request);
}
