package com.crossborder.copilot.domain.repository;

import com.crossborder.copilot.domain.model.FulfillmentOrder;
import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.interfaces.dto.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * DDD 领域仓储接口 · OMS 订单与异常工单仓储（依赖倒置：Domain 定义，Infrastructure 实现）。
 */
public interface OmsOrderRepository {

    List<ExceptionTicketDto> findTickets(String platformFilter);

    Optional<ExceptionTicketDto> findTicketByIdempotencyKey(String idempotencyKey);

    Optional<OrderRecord> findOrderByNo(String orderNo);

    Optional<FulfillmentOrder> findFulfillmentOrderByNo(String orderNo);

    List<OrderItemDto> findItemsByOrderId(Long orderId);

    List<WarehouseStockView> findWarehouseStocksBySkus(List<String> localSkus);

    Optional<Long> findWarehouseIdByCode(String warehouseCode);

    int reserveInventory(Long warehouseId, String localSku, int quantity);

    int updateOrderRerouteOptimistic(
            Long orderId,
            int expectedVersion,
            Long targetWarehouseId,
            String targetCarrierCode,
            BigDecimal newShippingFeeUsd);

    void markTicketExecuted(String ticketNo, String idempotencyKey, String approvedBy, BigDecimal savedUsd);

    int resolveSkuMapping(String platform, String marketplace, String platformSku, String localSku);

    void backfillOrderItemLocalSku(Long orderId, String platformSku, String localSku);

    Optional<String> findLocalSkuMapping(String platform, String marketplace, String platformSku);

    int countTotalMappings();

    int countMappedMappings();
}
