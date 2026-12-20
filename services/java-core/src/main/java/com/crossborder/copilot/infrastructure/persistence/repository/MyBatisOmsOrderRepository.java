package com.crossborder.copilot.infrastructure.persistence.repository;

import com.crossborder.copilot.domain.model.FulfillmentOrder;
import com.crossborder.copilot.domain.repository.OmsOrderRepository;
import com.crossborder.copilot.infrastructure.persistence.mapper.OmsMapper;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.interfaces.dto.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * DDD 基础设施层 · 基于 MyBatis-Plus 3.5.9 的 OMS 订单仓储实现。
 */
@Repository
public class MyBatisOmsOrderRepository implements OmsOrderRepository {

    private final OmsMapper omsMapper;

    public MyBatisOmsOrderRepository(OmsMapper omsMapper) {
        this.omsMapper = omsMapper;
    }

    @Override
    public List<ExceptionTicketDto> findTickets(String platformFilter) {
        return omsMapper.findTickets(platformFilter);
    }

    @Override
    public Optional<ExceptionTicketDto> findTicketByIdempotencyKey(String idempotencyKey) {
        return omsMapper.findTicketByIdempotencyKey(idempotencyKey);
    }

    @Override
    public Optional<OrderRecord> findOrderByNo(String orderNo) {
        return omsMapper.findOrderByNo(orderNo);
    }

    @Override
    public Optional<FulfillmentOrder> findFulfillmentOrderByNo(String orderNo) {
        return omsMapper.findOrderByNo(orderNo)
                .map(order -> new FulfillmentOrder(order, omsMapper.findItemsByOrderId(order.id())));
    }

    @Override
    public List<OrderItemDto> findItemsByOrderId(Long orderId) {
        return omsMapper.findItemsByOrderId(orderId);
    }

    @Override
    public List<WarehouseStockView> findWarehouseStocksBySkus(List<String> localSkus) {
        return omsMapper.findWarehouseStocksBySkus(localSkus);
    }

    @Override
    public Optional<Long> findWarehouseIdByCode(String warehouseCode) {
        return omsMapper.findWarehouseIdByCode(warehouseCode);
    }

    @Override
    public int reserveInventory(Long warehouseId, String localSku, int quantity) {
        return omsMapper.reserveInventory(warehouseId, localSku, quantity);
    }

    @Override
    public int updateOrderRerouteOptimistic(
            Long orderId,
            int expectedVersion,
            Long targetWarehouseId,
            String targetCarrierCode,
            BigDecimal newShippingFeeUsd) {
        return omsMapper.updateOrderRerouteOptimistic(
                orderId, expectedVersion, targetWarehouseId, targetCarrierCode, newShippingFeeUsd);
    }

    @Override
    public void markTicketExecuted(
            String ticketNo, String idempotencyKey, String approvedBy, BigDecimal savedUsd) {
        omsMapper.markTicketExecuted(ticketNo, idempotencyKey, approvedBy, savedUsd);
    }

    @Override
    public int resolveSkuMapping(String platform, String marketplace, String platformSku, String localSku) {
        return omsMapper.resolveSkuMapping(platform, marketplace, platformSku, localSku);
    }

    @Override
    public void backfillOrderItemLocalSku(Long orderId, String platformSku, String localSku) {
        omsMapper.backfillOrderItemLocalSku(orderId, platformSku, localSku);
    }

    @Override
    public Optional<String> findLocalSkuMapping(String platform, String marketplace, String platformSku) {
        return omsMapper.findLocalSkuMapping(platform, marketplace, platformSku);
    }

    @Override
    public int countTotalMappings() {
        return omsMapper.countTotalMappings();
    }

    @Override
    public int countMappedMappings() {
        return omsMapper.countMappedMappings();
    }
}
