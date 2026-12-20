package com.crossborder.copilot.interfaces.rest;

import com.crossborder.copilot.application.service.OmsAppService;
import com.crossborder.copilot.application.service.OmsRerouteAppService;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderResponse;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ResolveMappingResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public class OmsInternalController {

    private final OmsAppService omsAppService;
    private final OmsRerouteAppService omsRerouteAppService;

    @GetMapping("/tickets")
    public ResponseEntity<List<ExceptionTicketDto>> listTickets(
            @RequestParam(name = "platform", required = false) String platform) {
        return ResponseEntity.ok(omsAppService.listTickets(platform));
    }

    @GetMapping("/orders/{orderNo}")
    public ResponseEntity<OrderFulfillmentContext> getOrderContext(@PathVariable String orderNo) {
        return ResponseEntity.ok(omsAppService.getOrderFulfillmentContext(orderNo));
    }

    @PostMapping("/orders/{orderNo}/reroute")
    public ResponseEntity<RerouteOrderResponse> rerouteOrder(
            @PathVariable String orderNo,
            @Valid @RequestBody RerouteOrderRequest request) {
        return ResponseEntity.ok(omsRerouteAppService.rerouteOrder(orderNo, request));
    }

    @PostMapping("/mapping/resolve")
    public ResponseEntity<ResolveMappingResponse> resolveMapping(
            @Valid @RequestBody ResolveMappingRequest request) {
        return ResponseEntity.ok(omsAppService.resolveUnmappedSku(request));
    }
}
