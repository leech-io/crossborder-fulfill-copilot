package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.OmsAppService;
import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.domain.model.FulfillmentOrder;
import com.crossborder.copilot.domain.repository.OmsOrderRepository;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderFulfillmentContext;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ResolveMappingRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ResolveMappingResponse;
import com.crossborder.copilot.interfaces.dto.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用层实现 · OMS 工单查询与未映射 SKU 释放编排。
 */
@Service
public class OmsAppServiceImpl implements OmsAppService {

    private static final Logger log = LoggerFactory.getLogger(OmsAppServiceImpl.class);

    private final OmsOrderRepository omsOrderRepository;

    public OmsAppServiceImpl(OmsOrderRepository omsOrderRepository) {
        this.omsOrderRepository = omsOrderRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExceptionTicketDto> listTickets(String platformFilter) {
        return List.copyOf(omsOrderRepository.findTickets(platformFilter));
    }

    @Override
    @Transactional(readOnly = true)
    public OrderFulfillmentContext getOrderFulfillmentContext(String orderNo) {
        FulfillmentOrder aggregate = omsOrderRepository.findFulfillmentOrderByNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("Order not found: " + orderNo));
        List<String> localSkus = aggregate.distinctLocalSkus();
        List<WarehouseStockView> stocks = localSkus.isEmpty()
                ? List.of()
                : omsOrderRepository.findWarehouseStocksBySkus(localSkus);
        return new OrderFulfillmentContext(aggregate.order(), aggregate.items(), List.copyOf(stocks));
    }

    @Override
    @Transactional
    public ResolveMappingResponse resolveUnmappedSku(ResolveMappingRequest request) {
        int updated = omsOrderRepository.resolveSkuMapping(
                request.platform(), request.marketplace(), request.platformSku(), request.localSku());
        if (updated == 0) {
            throw DomainException.notFound("Mapping record not found for platformSku=" + request.platformSku());
        }
        OrderRecord order = omsOrderRepository.findOrderByNo(request.orderNo())
                .orElseThrow(() -> DomainException.notFound("Order not found: " + request.orderNo()));
        omsOrderRepository.backfillOrderItemLocalSku(order.id(), request.platformSku(), request.localSku());

        int orderUpdated = omsOrderRepository.updateOrderRerouteOptimistic(
                order.id(), order.version(), order.assignedWarehouseId(), order.carrierCode(), order.shippingFeeUsd());
        if (orderUpdated == 0) {
            throw DomainException.conflict("Order concurrently modified during mapping resolution: " + request.orderNo());
        }
        omsOrderRepository.markTicketExecuted(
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
