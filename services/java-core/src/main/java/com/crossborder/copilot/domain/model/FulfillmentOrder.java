package com.crossborder.copilot.domain.model;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderItemDto;
import com.crossborder.copilot.interfaces.dto.OmsDtos.OrderRecord;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * DDD 领域层 · OMS 履约订单聚合根（JDK 21 不可变充血 record 模型）。
 *
 * <p>封装与“订单改派”直接相关的核心不变式与领域计算：
 * 1. 订单行明细不能为空；
 * 2. 包含未映射 SKU 的订单严禁进入库存预占与改派流程；
 * 3. 构建按字典序排列的分布式锁键（warehouseId:localSku），从根源消除多 SKU 并发死锁；
 * 4. 精确计算本次改派节省的尾程运费（非负、保留 2 位小数）。
 */
public record FulfillmentOrder(OrderRecord order, List<OrderItemDto> items) {

    public FulfillmentOrder {
        Objects.requireNonNull(order, "order must not be null");
        items = items == null ? List.of() : List.copyOf(items);
    }

    public void assertReadyForReroute() {
        if (items.isEmpty()) {
            throw DomainException.badRequest("Order has no line items: " + order.orderNo());
        }
        for (OrderItemDto item : items) {
            if (item.localSku() == null || item.localSku().isBlank()) {
                throw DomainException.badRequest(
                        "Cannot reroute order containing unmapped SKU: " + item.platformSku());
            }
        }
    }

    /**
     * 按字典序生成锁键列表（warehouseId:localSku），保证并发事务以全局一致顺序加锁防死锁。
     */
    public List<String> buildSortedLockKeys(Long targetWarehouseId) {
        return items.stream()
                .map(OrderItemDto::localSku)
                .filter(Objects::nonNull)
                .map(sku -> targetWarehouseId + ":" + sku)
                .distinct()
                .sorted()
                .toList();
    }

    public List<String> distinctLocalSkus() {
        return items.stream()
                .map(OrderItemDto::localSku)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    public BigDecimal calculateSavedShippingFee(BigDecimal newShippingFeeUsd) {
        return order.shippingFeeUsd()
                .subtract(newShippingFeeUsd)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
