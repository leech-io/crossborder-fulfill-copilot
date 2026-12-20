package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.PlatformConnectorAppService;
import com.crossborder.copilot.interfaces.dto.ConnectorDtos.MultiPlatformSyncResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/connector")
public class ConnectorInternalController {

    private final PlatformConnectorAppService connectorAppService;

    public ConnectorInternalController(PlatformConnectorAppService connectorAppService) {
        this.connectorAppService = connectorAppService;
    }

    @PostMapping("/sync/trigger")
    public ResponseEntity<MultiPlatformSyncResponse> triggerSync(
            @RequestParam(name = "simulate429", defaultValue = "true") boolean simulate429) {
        return ResponseEntity.ok(connectorAppService.triggerSync(simulate429));
    }

    @GetMapping("/status")
    public ResponseEntity<MultiPlatformSyncResponse> getStatus() {
        return ResponseEntity.ok(connectorAppService.getLatestStatus());
    }
}
