package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.OmsRerouteAppService;
import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.domain.model.FulfillmentOrder;
import com.crossborder.copilot.domain.repository.DistributedLockPort;
import com.crossborder.copilot.domain.repository.OmsOrderRepository;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderRequest;
import com.crossborder.copilot.interfaces.dto.OmsDtos.RerouteOrderResponse;
import com.crossborder.copilot.interfaces.dto.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用层实现 · 订单改派事务编排（协调幂等校验 + 聚合根不变式 + 排序分布式锁 + 乐观锁落库）。
 */
@Service
public class OmsRerouteAppServiceImpl implements OmsRerouteAppService {

    private static final Logger log = LoggerFactory.getLogger(OmsRerouteAppServiceImpl.class);

    private final OmsOrderRepository omsOrderRepository;
    private final DistributedLockPort lockPort;

    public OmsRerouteAppServiceImpl(OmsOrderRepository omsOrderRepository, DistributedLockPort lockPort) {
        this.omsOrderRepository = omsOrderRepository;
        this.lockPort = lockPort;
    }

    @Override
    @Transactional
    public RerouteOrderResponse rerouteOrder(String orderNo, RerouteOrderRequest request) {
        // 1. 幂等重放检查（在获取任何分布式锁或扣减库存之前短路返回）
        Optional<ExceptionTicketDto> existing = omsOrderRepository.findTicketByIdempotencyKey(request.idempotencyKey());
        if (existing.isPresent() && "EXECUTED".equalsIgnoreCase(existing.get().approvalStatus())) {
            FulfillmentOrder currentAggregate = omsOrderRepository.findFulfillmentOrderByNo(orderNo)
                    .orElseThrow(() -> DomainException.notFound("Order not found: " + orderNo));
            OrderRecord current = currentAggregate.order();
            List<String> localSkus = currentAggregate.distinctLocalSkus();
            List<WarehouseStockView> currentStocks = localSkus.isEmpty()
                    ? List.of()
                    : omsOrderRepository.findWarehouseStocksBySkus(localSkus);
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

        // 2. 加载聚合根并执行领域前置不变式校验
        FulfillmentOrder aggregate = omsOrderRepository.findFulfillmentOrderByNo(orderNo)
                .orElseThrow(() -> DomainException.notFound("Order not found: " + orderNo));
        aggregate.assertReadyForReroute();

        Long targetWarehouseId = omsOrderRepository.findWarehouseIdByCode(request.targetWarehouseCode())
                .orElseThrow(() -> DomainException.badRequest(
                        "Unknown target warehouse: " + request.targetWarehouseCode()));

        // 3. 由聚合根生成字典序锁键，经端口获取排序分布式锁防死锁
        List<String> sortedLockKeys = aggregate.buildSortedLockKeys(targetWarehouseId);
        OrderRecord order = aggregate.order();

        return lockPort.executeWithOrderedLocks(sortedLockKeys, () -> {
            for (OrderItemDto item : aggregate.items()) {
                int reserved = omsOrderRepository.reserveInventory(targetWarehouseId, item.localSku(), item.quantity());
                if (reserved == 0) {
                    throw DomainException.conflict(
                            "Insufficient available stock at warehouse=" + request.targetWarehouseCode()
                                    + " for sku=" + item.localSku());
                }
            }

            int updated = omsOrderRepository.updateOrderRerouteOptimistic(
                    order.id(),
                    order.version(),
                    targetWarehouseId,
                    request.targetCarrierCode(),
                    request.newShippingFeeUsd());
            if (updated == 0) {
                throw DomainException.conflict(
                        "Order was concurrently modified (optimistic lock mismatch): " + orderNo);
            }

            BigDecimal savedUsd = aggregate.calculateSavedShippingFee(request.newShippingFeeUsd());
            String ticketNo = (request.ticketNo() != null && !request.ticketNo().isBlank())
                    ? request.ticketNo()
                    : orderNo;
            omsOrderRepository.markTicketExecuted(ticketNo, request.idempotencyKey(), request.approvedBy(), savedUsd);

            List<String> localSkus = aggregate.distinctLocalSkus();
            List<WarehouseStockView> refreshedStocks = localSkus.isEmpty()
                    ? List.of()
                    : omsOrderRepository.findWarehouseStocksBySkus(localSkus);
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
