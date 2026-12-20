package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.SandboxResetAppService;
import com.crossborder.copilot.interfaces.dto.SandboxDtos.ResetResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/sandbox")
public class SandboxInternalController {

    private final SandboxResetAppService sandboxResetAppService;

    public SandboxInternalController(SandboxResetAppService sandboxResetAppService) {
        this.sandboxResetAppService = sandboxResetAppService;
    }

    @PostMapping("/reset")
    public ResponseEntity<ResetResult> resetSandbox() {
        return ResponseEntity.ok(sandboxResetAppService.resetSandboxData());
    }
}
