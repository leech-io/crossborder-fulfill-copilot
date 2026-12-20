package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.FinReconciliationAppService;
import com.crossborder.copilot.interfaces.dto.FinDtos.ReconciliationSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/fin")
@RequiredArgsConstructor
public class FinInternalController {

    private final FinReconciliationAppService finReconciliationAppService;

    @GetMapping("/reconciliation/summary")
    public ResponseEntity<ReconciliationSummaryResponse> getSummary() {
        return ResponseEntity.ok(finReconciliationAppService.getReconciliationSummary());
    }
}
