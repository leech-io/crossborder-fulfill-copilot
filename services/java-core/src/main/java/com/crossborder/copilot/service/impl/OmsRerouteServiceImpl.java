package com.crossborder.copilot.service.impl;

import com.crossborder.copilot.common.DistributedLockManager;
import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.dto.OmsDtos.RerouteOrderResponse;
import com.crossborder.copilot.dto.OmsDtos.WarehouseStockView;
import com.crossborder.copilot.mapper.OmsMapper;
import com.crossborder.copilot.service.OmsRerouteService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OmsRerouteServiceImpl implements OmsRerouteService {

    private static final Logger log = LoggerFactory.getLogger(OmsRerouteServiceImpl.class);

    private final OmsMapper omsMapper;
    private final DistributedLockManager lockManager;

    public OmsRerouteServiceImpl(OmsMapper omsMapper, DistributedLockManager lockManager) {
        this.omsMapper = omsMapper;
        this.lockManager = lockManager;
    }

    @Override
    @Transactional
    public RerouteOrderResponse rerouteOrder(String orderNo, RerouteOrderRequest request) {
        // 1. Idempotency check BEFORE acquiring distributed locks or mutating inventory
        Optional<ExceptionTicketDto> existing = omsMapper.findTicketByIdempotencyKey(request.idempotencyKey());
        if (existing.isPresent() && "EXECUTED".equalsIgnoreCase(existing.get().approvalStatus())) {
            OrderRecord current = omsMapper.findOrderByNo(orderNo)
                    .orElseThrow(() -> DomainException.notFound("Order not found: " + orderNo));
            List<String> localSkus = omsMapper.findItemsByOrderId(current.id()).stream()
                    .map(OrderItemDto::localSku)
                    .filter(Objects::nonNull)
                    .toList();
            List<WarehouseStockView> currentStocks = localSkus.isEmpty()
                    ? List.of()
                    : omsMapper.findWarehouseStocksBySkus(localSkus);
            log.info("reroute_idempotent_replay orderNo={} idempotencyKey={}", orderNo, request.idempotencyKey());
            return new RerouteOrderResponse(
                    orderNo,
                    "AUDIT-REPLAY-" + request.idempotencyKey(),
                    true,
                    current.status(),
                    current.status(),
                    current.assignedWarehouseCode(),
                    current.assignedWarehouseCode(),
                    current.carrierCode(),
                    current.carrierCode(),
                    current.shippingFeeUsd(),
                    current.shippingFeeUsd(),
                    existing.get().estimatedSavingUsd(),
                    List.copyOf(currentStocks));
        }

        OrderRecord order = omsMapper.findOrderByNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("Order not found: " + orderNo));
        Long targetWarehouseId = omsMapper.findWarehouseIdByCode(request.targetWarehouseCode())
                .orElseThrow(() -> DomainException.badRequest(
                        "Unknown target warehouse: " + request.targetWarehouseCode()));
        List<OrderItemDto> items = omsMapper.findItemsByOrderId(order.id());
        if (items.isEmpty()) {
            throw DomainException.badRequest("Order has no line items: " + orderNo);
        }

        // 2. Build lexicographically sorted lock keys (warehouseId:localSku) to prevent deadlocks
        List<String> sortedLockKeys = items.stream()
                .map(OrderItemDto::localSku)
                .filter(Objects::nonNull)
                .map(sku -> targetWarehouseId + ":" + sku)
                .distinct()
                .sorted()
                .toList();

        return lockManager.executeWithOrderedLocks(sortedLockKeys, () -> {
            for (OrderItemDto item : items) {
                if (item.localSku() == null) {
                    throw DomainException.badRequest(
                            "Cannot reroute order containing unmapped SKU: " + item.platformSku());
                }
                int reserved = omsMapper.reserveInventory(targetWarehouseId, item.localSku(), item.quantity());
                if (reserved == 0) {
                    throw DomainException.conflict(
                            "Insufficient available stock at warehouse=" + request.targetWarehouseCode()
                                    + " for sku=" + item.localSku());
                }
            }

            int updated = omsMapper.updateOrderRerouteOptimistic(
                    order.id(),
                    order.version(),
                    targetWarehouseId,
                    request.targetCarrierCode(),
                    request.newShippingFeeUsd());
            if (updated == 0) {
                throw DomainException.conflict(
                        "Order was concurrently modified (optimistic lock mismatch): " + orderNo);
            }

            BigDecimal savedUsd = order.shippingFeeUsd()
                    .subtract(request.newShippingFeeUsd())
                    .max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);

            String ticketNo = (request.ticketNo() != null && !request.ticketNo().isBlank())
                    ? request.ticketNo()
                    : orderNo;
            omsMapper.markTicketExecuted(ticketNo, request.idempotencyKey(), request.approvedBy(), savedUsd);

            List<String> localSkus = items.stream()
                    .map(OrderItemDto::localSku)
                    .filter(Objects::nonNull)
                    .toList();
            List<WarehouseStockView> refreshedStocks = localSkus.isEmpty()
                    ? List.of()
                    : omsMapper.findWarehouseStocksBySkus(localSkus);
            String auditId = "AUDIT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

            log.info("order_rerouted auditId={} orderNo={} {}->{} {}->{} savedUsd={}",
                    auditId, orderNo, order.assignedWarehouseCode(), request.targetWarehouseCode(),
                    order.carrierCode(), request.targetCarrierCode(), savedUsd);

            return new RerouteOrderResponse(
                    orderNo,
                    auditId,
                    false,
                    order.status(),
                    "ALLOCATED",
                    order.assignedWarehouseCode(),
                    request.targetWarehouseCode(),
                    order.carrierCode(),
                    request.targetCarrierCode(),
                    order.shippingFeeUsd().setScale(2, RoundingMode.HALF_UP),
                    request.newShippingFeeUsd().setScale(2, RoundingMode.HALF_UP),
                    savedUsd,
                    List.copyOf(refreshedStocks));
        });
    }
}
