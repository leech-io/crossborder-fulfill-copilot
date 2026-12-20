package com.crossborder.copilot.controller;

import com.crossborder.copilot.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.dto.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.dto.OmsDtos.RerouteOrderResponse;
import com.crossborder.copilot.dto.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.dto.OmsDtos.ResolveMappingResponse;
import com.crossborder.copilot.service.OmsRerouteService;
import com.crossborder.copilot.service.OmsService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/oms")
public class OmsInternalController {

    private final OmsService omsService;
    private final OmsRerouteService omsRerouteService;

    public OmsInternalController(OmsService omsService, OmsRerouteService omsRerouteService) {
        this.omsService = omsService;
        this.omsRerouteService = omsRerouteService;
    }

    @GetMapping("/tickets")
    public ResponseEntity<List<ExceptionTicketDto>> listTickets(
            @RequestParam(name = "platform", required = false) String platform) {
        return ResponseEntity.ok(omsService.listTickets(platform));
    }

    @GetMapping("/orders/{orderNo}")
    public ResponseEntity<OrderFulfillmentContext> getOrderContext(@PathVariable String orderNo) {
        return ResponseEntity.ok(omsService.getOrderFulfillmentContext(orderNo));
    }

    @PostMapping("/orders/{orderNo}/reroute")
    public ResponseEntity<RerouteOrderResponse> rerouteOrder(
            @PathVariable String orderNo,
            @Valid @RequestBody RerouteOrderRequest request) {
        return ResponseEntity.ok(omsRerouteService.rerouteOrder(orderNo, request));
    }

    @PostMapping("/mapping/resolve")
    public ResponseEntity<ResolveMappingResponse> resolveMapping(
            @Valid @RequestBody ResolveMappingRequest request) {
        return ResponseEntity.ok(omsService.resolveUnmappedSku(request));
    }
}
