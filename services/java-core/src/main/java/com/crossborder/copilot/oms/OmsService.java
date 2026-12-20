package com.crossborder.copilot.oms;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.oms.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.oms.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.oms.OmsDtos.OrderItemDto;
import com.crossborder.copilot.oms.OmsDtos.OrderRecord;
import com.crossborder.copilot.oms.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.oms.OmsDtos.ResolveMappingResponse;
import com.crossborder.copilot.oms.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OmsService {

    private static final Logger log = LoggerFactory.getLogger(OmsService.class);

    private final OmsMapper omsMapper;

    public OmsService(OmsMapper omsMapper) {
        this.omsMapper = omsMapper;
    }

    @Transactional(readOnly = true)
    public List<ExceptionTicketDto> listTickets(String platformFilter) {
        return List.copyOf(omsMapper.findTickets(platformFilter));
    }

    @Transactional(readOnly = true)
    public OrderFulfillmentContext getOrderFulfillmentContext(String orderNo) {
        OrderRecord order = omsMapper.findOrderByNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("Order not found: " + orderNo));
        List<OrderItemDto> items = omsMapper.findItemsByOrderId(order.id());
        List<String> localSkus = items.stream()
                .map(OrderItemDto::localSku)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        List<WarehouseStockView> stocks = localSkus.isEmpty()
                ? List.of()
                : omsMapper.findWarehouseStocksBySkus(localSkus);
        return new OrderFulfillmentContext(order, List.copyOf(items), List.copyOf(stocks));
    }

    @Transactional
    public ResolveMappingResponse resolveUnmappedSku(ResolveMappingRequest request) {
        int updated = omsMapper.resolveSkuMapping(
                request.platform(), request.marketplace(), request.platformSku(), request.localSku());
        if (updated == 0) {
            throw DomainException.notFound("Mapping record not found for platformSku=" + request.platformSku());
        }
        OrderRecord order = omsMapper.findOrderByNo(request.orderNo())
                .orElseThrow(() -> DomainException.notFound("Order not found: " + request.orderNo()));
        omsMapper.backfillOrderItemLocalSku(order.id(), request.platformSku(), request.localSku());

        int orderUpdated = omsMapper.updateOrderRerouteOptimistic(
                order.id(), order.version(), order.assignedWarehouseId(), order.carrierCode(), order.shippingFeeUsd());
        if (orderUpdated == 0) {
            throw DomainException.conflict("Order concurrently modified during mapping resolution: " + request.orderNo());
        }
        omsMapper.markTicketExecuted(
                request.orderNo(), "map-" + request.orderNo() + "-" + request.localSku(),
                request.approvedBy(), BigDecimal.ZERO);

        log.info("sku_mapping_resolved platformSku={} localSku={} orderNo={} by={}",
                request.platformSku(), request.localSku(), request.orderNo(), request.approvedBy());

        return new ResolveMappingResponse(
                request.platformSku(),
                request.localSku(),
                request.orderNo(),
                "ALLOCATED",
                "已完成多平台 SKU 映射并自动释放订单履约");
    }
}
