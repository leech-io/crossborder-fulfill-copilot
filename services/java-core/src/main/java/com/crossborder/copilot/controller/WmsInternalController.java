package com.crossborder.copilot.controller;

import com.crossborder.copilot.dto.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.dto.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.service.WmsReplenishmentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/wms")
public class WmsInternalController {

    private final WmsReplenishmentService wmsReplenishmentService;

    public WmsInternalController(WmsReplenishmentService wmsReplenishmentService) {
        this.wmsReplenishmentService = wmsReplenishmentService;
    }

    @GetMapping("/inventory/radar")
    public ResponseEntity<InventoryRadarResponse> getInventoryRadar() {
        return ResponseEntity.ok(wmsReplenishmentService.getInventoryRadar());
    }

    @PostMapping("/replenishment/calc")
    public ResponseEntity<ReplenishmentRecommendation> calculateReplenishment(
            @Valid @RequestBody ReplenishmentCalculationRequest request) {
        return ResponseEntity.ok(wmsReplenishmentService.calculateReplenishment(request));
    }
}
