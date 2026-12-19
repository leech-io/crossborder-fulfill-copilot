package com.crossborder.copilot.sandbox;

import com.crossborder.copilot.sandbox.SandboxResetService.ResetResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/sandbox")
public class SandboxInternalController {

    private final SandboxResetService sandboxResetService;

    public SandboxInternalController(SandboxResetService sandboxResetService) {
        this.sandboxResetService = sandboxResetService;
    }

    @PostMapping("/reset")
    public ResponseEntity<ResetResult> resetSandbox() {
        return ResponseEntity.ok(sandboxResetService.resetSandboxData());
    }
}
