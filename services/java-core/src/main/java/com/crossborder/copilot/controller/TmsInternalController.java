package com.crossborder.copilot.controller;

import com.crossborder.copilot.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateResponse;
import com.crossborder.copilot.service.TmsRateEngineService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/tms/rates")
public class TmsInternalController {

    private final TmsRateEngineService tmsRateEngineService;

    public TmsInternalController(TmsRateEngineService tmsRateEngineService) {
        this.tmsRateEngineService = tmsRateEngineService;
    }

    @PostMapping("/compare")
    public ResponseEntity<RateCompareResponse> compareChannels(@Valid @RequestBody RateCompareRequest request) {
        return ResponseEntity.ok(tmsRateEngineService.compareChannels(request));
    }

    @PostMapping("/split-vs-consolidate")
    public ResponseEntity<SplitVsConsolidateResponse> compareSplitVsConsolidate(
            @Valid @RequestBody SplitVsConsolidateRequest request) {
        return ResponseEntity.ok(tmsRateEngineService.compareSplitVsConsolidate(request));
    }
}
