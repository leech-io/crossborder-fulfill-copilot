package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.TmsRateEngineAppService;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/tms/rates")
public class TmsInternalController {

    private final TmsRateEngineAppService tmsRateEngineAppService;

    public TmsInternalController(TmsRateEngineAppService tmsRateEngineAppService) {
        this.tmsRateEngineAppService = tmsRateEngineAppService;
    }

    @PostMapping("/compare")
    public ResponseEntity<RateCompareResponse> compareChannels(@Valid @RequestBody RateCompareRequest request) {
        return ResponseEntity.ok(tmsRateEngineAppService.compareChannels(request));
    }

    @PostMapping("/split-vs-consolidate")
    public ResponseEntity<SplitVsConsolidateResponse> compareSplitVsConsolidate(
            @Valid @RequestBody SplitVsConsolidateRequest request) {
        return ResponseEntity.ok(tmsRateEngineAppService.compareSplitVsConsolidate(request));
    }
}
