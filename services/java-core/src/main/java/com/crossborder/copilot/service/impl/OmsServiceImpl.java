package com.crossborder.copilot.service.impl;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.dto.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.dto.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.dto.OmsDtos.ResolveMappingResponse;
import com.crossborder.copilot.dto.OmsDtos.WarehouseStockView;
import com.crossborder.copilot.mapper.OmsMapper;
import com.crossborder.copilot.service.OmsService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OmsServiceImpl implements OmsService {

    private static final Logger log = LoggerFactory.getLogger(OmsServiceImpl.class);

    private final OmsMapper omsMapper;

    public OmsServiceImpl(OmsMapper omsMapper) {
        this.omsMapper = omsMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExceptionTicketDto> listTickets(String platformFilter) {
        return List.copyOf(omsMapper.findTickets(platformFilter));
    }

    @Override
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

    @Override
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
