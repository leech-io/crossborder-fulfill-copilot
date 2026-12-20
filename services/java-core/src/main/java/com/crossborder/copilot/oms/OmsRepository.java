package com.crossborder.copilot.oms;

import com.crossborder.copilot.oms.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.oms.OmsDtos.OrderItemDto;
import com.crossborder.copilot.oms.OmsDtos.OrderRecord;
import com.crossborder.copilot.oms.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class OmsRepository {

    private final JdbcClient jdbcClient;

    public OmsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<ExceptionTicketDto> findTickets(String platformFilter) {
        boolean filterPlatform = platformFilter != null
                && !platformFilter.isBlank()
                && !"ALL".equalsIgnoreCase(platformFilter);
        String sql = filterPlatform
                ? """
                  SELECT id, ticket_no, order_no, platform, ticket_type, title, summary,
                         thread_id, diagnosis_summary, recommended_action_json,
                         estimated_saving_usd, approval_status, idempotency_key, approved_by, resolved_ms
                  FROM oms_exception_ticket
                  WHERE platform = :platform
                  ORDER BY id ASC
                  """
                : """
                  SELECT id, ticket_no, order_no, platform, ticket_type, title, summary,
                         thread_id, diagnosis_summary, recommended_action_json,
                         estimated_saving_usd, approval_status, idempotency_key, approved_by, resolved_ms
                  FROM oms_exception_ticket
                  ORDER BY id ASC
                  """;
        var statementSpec = jdbcClient.sql(sql);
        if (filterPlatform) {
            statementSpec = statementSpec.param("platform", platformFilter.toUpperCase());
        }
        return statementSpec.query(this::mapTicket).list();
    }

    public Optional<ExceptionTicketDto> findTicketByIdempotencyKey(String idempotencyKey) {
        String sql = """
                SELECT id, ticket_no, order_no, platform, ticket_type, title, summary,
                       thread_id, diagnosis_summary, recommended_action_json,
                       estimated_saving_usd, approval_status, idempotency_key, approved_by, resolved_ms
                FROM oms_exception_ticket
                WHERE idempotency_key = :idempotencyKey
                """;
        return jdbcClient.sql(sql)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapTicket)
                .optional();
    }

    public Optional<OrderRecord> findOrderByNo(String orderNo) {
        String sql = """
                SELECT o.id, o.order_no, o.platform, o.marketplace, o.platform_order_id,
                       o.platform_updated_at, o.dest_country, o.dest_zip, o.dest_zone,
                       o.assigned_warehouse_id, w.warehouse_code, o.carrier_code,
                       o.shipping_fee_usd, o.order_amount_usd, o.status, o.exception_type, o.version
                FROM oms_order o
                LEFT JOIN wms_warehouse w ON w.id = o.assigned_warehouse_id
                WHERE o.order_no = :orderNo
                """;
        return jdbcClient.sql(sql)
                .param("orderNo", orderNo)
                .query((resultSet, rowNum) -> {
                    Timestamp updatedAt = resultSet.getTimestamp("platform_updated_at");
                    return new OrderRecord(
                            resultSet.getLong("id"),
                            resultSet.getString("order_no"),
                            resultSet.getString("platform"),
                            resultSet.getString("marketplace"),
                            resultSet.getString("platform_order_id"),
                            updatedAt != null ? updatedAt.toInstant() : Instant.now(),
                            resultSet.getString("dest_country"),
                            resultSet.getString("dest_zip"),
                            resultSet.getString("dest_zone"),
                            resultSet.getObject("assigned_warehouse_id", Long.class),
                            resultSet.getString("warehouse_code"),
                            resultSet.getString("carrier_code"),
                            resultSet.getBigDecimal("shipping_fee_usd"),
                            resultSet.getBigDecimal("order_amount_usd"),
                            resultSet.getString("status"),
                            resultSet.getString("exception_type"),
                            resultSet.getInt("version"));
                })
                .optional();
    }

    public List<OrderItemDto> findItemsByOrderId(Long orderId) {
        String sql = """
                SELECT id, local_sku, platform_sku, qty, weight_kg, length_cm, width_cm, height_cm,
                       unit_price_usd, unit_cost_usd
                FROM oms_order_item
                WHERE order_id = :orderId
                ORDER BY id ASC
                """;
        return jdbcClient.sql(sql)
                .param("orderId", orderId)
                .query((resultSet, rowNum) -> new OrderItemDto(
                        resultSet.getLong("id"),
                        resultSet.getString("local_sku"),
                        resultSet.getString("platform_sku"),
                        resultSet.getInt("qty"),
                        resultSet.getBigDecimal("weight_kg"),
                        resultSet.getBigDecimal("length_cm"),
                        resultSet.getBigDecimal("width_cm"),
                        resultSet.getBigDecimal("height_cm"),
                        resultSet.getBigDecimal("unit_price_usd"),
                        resultSet.getBigDecimal("unit_cost_usd")))
                .list();
    }

    public List<WarehouseStockView> findWarehouseStocksBySkus(List<String> localSkus) {
        if (localSkus == null || localSkus.isEmpty()) {
            return List.of();
        }
        String sql = """
                SELECT i.warehouse_id, w.warehouse_code, w.name AS warehouse_name,
                       i.local_sku, i.available_qty, i.reserved_qty, i.in_transit_qty, i.age_days
                FROM wms_inventory i
                JOIN wms_warehouse w ON w.id = i.warehouse_id
                WHERE i.local_sku IN (:localSkus)
                ORDER BY i.local_sku, i.warehouse_id
                """;
        return jdbcClient.sql(sql)
                .param("localSkus", localSkus)
                .query((resultSet, rowNum) -> new WarehouseStockView(
                        resultSet.getLong("warehouse_id"),
                        resultSet.getString("warehouse_code"),
                        resultSet.getString("warehouse_name"),
                        resultSet.getString("local_sku"),
                        resultSet.getInt("available_qty"),
                        resultSet.getInt("reserved_qty"),
                        resultSet.getInt("in_transit_qty"),
                        resultSet.getInt("age_days")))
                .list();
    }

    public Optional<Long> findWarehouseIdByCode(String warehouseCode) {
        return jdbcClient.sql("SELECT id FROM wms_warehouse WHERE warehouse_code = :warehouseCode")
                .param("warehouseCode", warehouseCode)
                .query(Long.class)
                .optional();
    }

    public int reserveInventory(Long warehouseId, String localSku, int quantity) {
        String sql = """
                UPDATE wms_inventory
                SET available_qty = available_qty - :quantity,
                    reserved_qty = reserved_qty + :quantity,
                    version = version + 1
                WHERE warehouse_id = :warehouseId
                  AND local_sku = :localSku
                  AND available_qty >= :quantity
                """;
        return jdbcClient.sql(sql)
                .param("quantity", quantity)
                .param("warehouseId", warehouseId)
                .param("localSku", localSku)
                .update();
    }

    public int updateOrderRerouteOptimistic(
            Long orderId,
            int expectedVersion,
            Long targetWarehouseId,
            String targetCarrierCode,
            BigDecimal newShippingFeeUsd) {
        String sql = """
                UPDATE oms_order
                SET assigned_warehouse_id = :targetWarehouseId,
                    carrier_code = :targetCarrierCode,
                    shipping_fee_usd = :newShippingFeeUsd,
                    status = 'ALLOCATED',
                    exception_type = NULL,
                    version = version + 1
                WHERE id = :orderId AND version = :expectedVersion
                """;
        return jdbcClient.sql(sql)
                .param("targetWarehouseId", targetWarehouseId)
                .param("targetCarrierCode", targetCarrierCode)
                .param("newShippingFeeUsd", newShippingFeeUsd)
                .param("orderId", orderId)
                .param("expectedVersion", expectedVersion)
                .update();
    }

    public void markTicketExecuted(
            String ticketNo, String idempotencyKey, String approvedBy, BigDecimal savedUsd) {
        String sql = """
                UPDATE oms_exception_ticket
                SET approval_status = 'EXECUTED',
                    idempotency_key = :idempotencyKey,
                    approved_by = :approvedBy,
                    estimated_saving_usd = :savedUsd
                WHERE ticket_no = :ticketNo
                """;
        jdbcClient.sql(sql)
                .param("idempotencyKey", idempotencyKey)
                .param("approvedBy", approvedBy)
                .param("savedUsd", savedUsd)
                .param("ticketNo", ticketNo)
                .update();
    }

    public int resolveSkuMapping(String platform, String marketplace, String platformSku, String localSku) {
        String sql = """
                UPDATE platform_sku_mapping
                SET local_sku = :localSku,
                    mapping_status = 'MAPPED'
                WHERE platform = :platform
                  AND marketplace = :marketplace
                  AND platform_sku = :platformSku
                """;
        return jdbcClient.sql(sql)
                .param("localSku", localSku)
                .param("platform", platform.toUpperCase())
                .param("marketplace", marketplace.toUpperCase())
                .param("platformSku", platformSku)
                .update();
    }

    public void backfillOrderItemLocalSku(Long orderId, String platformSku, String localSku) {
        String sql = "UPDATE oms_order_item SET local_sku = :localSku "
                + "WHERE order_id = :orderId AND platform_sku = :platformSku";
        jdbcClient.sql(sql)
                .param("localSku", localSku)
                .param("orderId", orderId)
                .param("platformSku", platformSku)
                .update();
    }

    public Optional<String> findLocalSkuMapping(String platform, String marketplace, String platformSku) {
        String sql = """
                SELECT local_sku
                FROM platform_sku_mapping
                WHERE platform = :platform AND marketplace = :marketplace AND platform_sku = :platformSku
                  AND mapping_status = 'MAPPED' AND local_sku IS NOT NULL
                """;
        return jdbcClient.sql(sql)
                .param("platform", platform)
                .param("marketplace", marketplace)
                .param("platformSku", platformSku)
                .query(String.class)
                .optional();
    }

    public double calculateMappingCoveragePercent() {
        Integer total = jdbcClient.sql("SELECT COUNT(*) FROM platform_sku_mapping").query(Integer.class).single();
        if (total == null || total == 0) {
            return 100.0;
        }
        Integer mapped = jdbcClient.sql("SELECT COUNT(*) FROM platform_sku_mapping WHERE mapping_status = 'MAPPED'")
                .query(Integer.class)
                .single();
        return Math.round(((mapped != null ? mapped : 0) * 1000.0) / total) / 10.0;
    }

    private ExceptionTicketDto mapTicket(ResultSet resultSet, int rowNum) throws SQLException {
        return new ExceptionTicketDto(
                resultSet.getLong("id"),
                resultSet.getString("ticket_no"),
                resultSet.getString("order_no"),
                resultSet.getString("platform"),
                resultSet.getString("ticket_type"),
                resultSet.getString("title"),
                resultSet.getString("summary"),
                resultSet.getString("thread_id"),
                resultSet.getString("diagnosis_summary"),
                resultSet.getString("recommended_action_json"),
                resultSet.getBigDecimal("estimated_saving_usd"),
                resultSet.getString("approval_status"),
                resultSet.getString("idempotency_key"),
                resultSet.getString("approved_by"),
                resultSet.getObject("resolved_ms", Integer.class));
    }
}
