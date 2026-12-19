package com.crossborder.copilot.fin;

import com.crossborder.copilot.fin.FinDtos.ReconciliationSummaryResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/fin")
public class FinInternalController {

    private final FinReconciliationService finReconciliationService;

    public FinInternalController(FinReconciliationService finReconciliationService) {
        this.finReconciliationService = finReconciliationService;
    }

    @GetMapping("/reconciliation/summary")
    public ResponseEntity<ReconciliationSummaryResponse> getSummary() {
        return ResponseEntity.ok(finReconciliationService.getReconciliationSummary());
    }
}
