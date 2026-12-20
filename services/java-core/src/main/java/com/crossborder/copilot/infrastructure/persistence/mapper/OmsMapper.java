package com.crossborder.copilot.infrastructure.persistence.mapper;

import com.crossborder.copilot.interfaces.dto.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import com.crossborder.copilot.interfaces.dto.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface OmsMapper {

    List<ExceptionTicketDto> findTickets(@Param("platformFilter") String platformFilter);

    Optional<ExceptionTicketDto> findTicketByIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

    Optional<OrderRecord> findOrderByNo(@Param("orderNo") String orderNo);

    List<OrderItemDto> findItemsByOrderId(@Param("orderId") Long orderId);

    List<WarehouseStockView> findWarehouseStocksBySkus(@Param("localSkus") List<String> localSkus);

    Optional<Long> findWarehouseIdByCode(@Param("warehouseCode") String warehouseCode);

    int reserveInventory(
            @Param("warehouseId") Long warehouseId,
            @Param("localSku") String localSku,
            @Param("quantity") int quantity);

    int updateOrderRerouteOptimistic(
            @Param("orderId") Long orderId,
            @Param("expectedVersion") int expectedVersion,
            @Param("targetWarehouseId") Long targetWarehouseId,
            @Param("targetCarrierCode") String targetCarrierCode,
            @Param("newShippingFeeUsd") BigDecimal newShippingFeeUsd);

    void markTicketExecuted(
            @Param("ticketNo") String ticketNo,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("approvedBy") String approvedBy,
            @Param("savedUsd") BigDecimal savedUsd);

    int resolveSkuMapping(
            @Param("platform") String platform,
            @Param("marketplace") String marketplace,
            @Param("platformSku") String platformSku,
            @Param("localSku") String localSku);

    void backfillOrderItemLocalSku(
            @Param("orderId") Long orderId,
            @Param("platformSku") String platformSku,
            @Param("localSku") String localSku);

    Optional<String> findLocalSkuMapping(
            @Param("platform") String platform,
            @Param("marketplace") String marketplace,
            @Param("platformSku") String platformSku);

    int countTotalMappings();

    int countMappedMappings();
}
