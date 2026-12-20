package com.crossborder.copilot.controller;

import com.crossborder.copilot.dto.ConnectorDtos.MultiPlatformSyncResponse;
import com.crossborder.copilot.service.PlatformConnectorService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/connector")
public class ConnectorInternalController {

    private final PlatformConnectorService connectorService;

    public ConnectorInternalController(PlatformConnectorService connectorService) {
        this.connectorService = connectorService;
    }

    @PostMapping("/sync/trigger")
    public ResponseEntity<MultiPlatformSyncResponse> triggerSync(
            @RequestParam(name = "simulate429", defaultValue = "true") boolean simulate429) {
        return ResponseEntity.ok(connectorService.triggerSync(simulate429));
    }

    @GetMapping("/status")
    public ResponseEntity<MultiPlatformSyncResponse> getStatus() {
        return ResponseEntity.ok(connectorService.getLatestStatus());
    }
}
