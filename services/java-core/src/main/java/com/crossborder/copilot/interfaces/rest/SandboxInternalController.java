package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.SandboxResetAppService;
import com.crossborder.copilot.interfaces.dto.SandboxDtos.ResetResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/sandbox")
@RequiredArgsConstructor
public class SandboxInternalController {

    private final SandboxResetAppService sandboxResetAppService;

    @PostMapping("/reset")
    public ResponseEntity<ResetResult> resetSandbox() {
        return ResponseEntity.ok(sandboxResetAppService.resetSandboxData());
    }
}
