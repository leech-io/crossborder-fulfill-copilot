package com.crossborder.copilot.interfaces.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OmsDtos {

    private OmsDtos() {}

    public record ExceptionTicketDto(
            Long id,
            String ticketNo,
            String orderNo,
            String platform,
            String ticketType,
            String title,
            String summary,
            String threadId,
            String diagnosisSummary,
            String recommendedActionJson,
            BigDecimal estimatedSavingUsd,
            String approvalStatus,
            String idempotencyKey,
            String approvedBy,
            Integer resolvedMillis) {}

    public record OrderItemDto(
            Long id,
            String localSku,
            String platformSku,
            int quantity,
            BigDecimal weightKg,
            BigDecimal lengthCm,
            BigDecimal widthCm,
            BigDecimal heightCm,
            BigDecimal unitPriceUsd,
            BigDecimal unitCostUsd) {}

    public record OrderRecord(
            Long id,
            String orderNo,
            String platform,
            String marketplace,
            String platformOrderId,
            Instant platformUpdatedAt,
            String destinationCountry,
            String destinationZip,
            String destinationZone,
            Long assignedWarehouseId,
            String assignedWarehouseCode,
            String carrierCode,
            BigDecimal shippingFeeUsd,
            BigDecimal orderAmountUsd,
            String status,
            String exceptionType,
            int version) {}

    public record WarehouseStockView(
            Long warehouseId,
            String warehouseCode,
            String warehouseName,
            String localSku,
            int availableQuantity,
            int reservedQuantity,
            int inTransitQuantity,
            int ageDays) {}

    public record OrderFulfillmentContext(
            OrderRecord order,
            List<OrderItemDto> items,
            List<WarehouseStockView> warehouseStocks) {}

    public record RerouteOrderRequest(
            @NotBlank String targetWarehouseCode,
            @NotBlank String targetCarrierCode,
            @NotNull BigDecimal newShippingFeeUsd,
            @NotBlank String idempotencyKey,
            @NotBlank String approvedBy,
            String ticketNo) {}

    public record RerouteOrderResponse(
            String orderNo,
            String auditId,
            boolean idempotentReplay,
            String previousStatus,
            String newStatus,
            String previousWarehouseCode,
            String newWarehouseCode,
            String previousCarrierCode,
            String newCarrierCode,
            BigDecimal previousShippingFeeUsd,
            BigDecimal newShippingFeeUsd,
            BigDecimal savedUsd,
            List<WarehouseStockView> updatedStocks) {}

    public record ResolveMappingRequest(
            @NotBlank String platform,
            @NotBlank String marketplace,
            @NotBlank String platformSku,
            @NotBlank String localSku,
            @NotBlank String orderNo,
            @NotBlank String approvedBy) {}

    public record ResolveMappingResponse(
            String platformSku,
            String localSku,
            String orderNo,
            String newOrderStatus,
            String message) {}
}
