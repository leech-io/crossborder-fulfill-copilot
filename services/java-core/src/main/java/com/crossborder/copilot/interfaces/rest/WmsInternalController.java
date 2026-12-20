package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.WmsReplenishmentAppService;
import com.crossborder.copilot.interfaces.dto.WmsDtos.InventoryRadarResponse;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentCalculationRequest;
import com.crossborder.copilot.interfaces.dto.WmsDtos.ReplenishmentRecommendation;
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

    private final WmsReplenishmentAppService wmsReplenishmentAppService;

    public WmsInternalController(WmsReplenishmentAppService wmsReplenishmentAppService) {
        this.wmsReplenishmentAppService = wmsReplenishmentAppService;
    }

    @GetMapping("/inventory/radar")
    public ResponseEntity<InventoryRadarResponse> getInventoryRadar() {
        return ResponseEntity.ok(wmsReplenishmentAppService.getInventoryRadar());
    }

    @PostMapping("/replenishment/calc")
    public ResponseEntity<ReplenishmentRecommendation> calculateReplenishment(
            @Valid @RequestBody ReplenishmentCalculationRequest request) {
        return ResponseEntity.ok(wmsReplenishmentAppService.calculateReplenishment(request));
    }
}
