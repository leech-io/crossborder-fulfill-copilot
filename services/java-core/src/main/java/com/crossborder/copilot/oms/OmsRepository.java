package com.crossborder.copilot.oms;

import com.crossborder.copilot.oms.OmsDtos.ExceptionTicketDto;
import com.crossborder.copilot.oms.OmsDtos.OrderItemDto;
import com.crossborder.copilot.oms.OmsDtos.OrderRecord;
import com.crossborder.copilot.oms.OmsDtos.WarehouseStockView;
import java.math.BigDecimal;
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
        boolean filterPlatform = platformFilter != null && !platformFilter.isBlank() && !"ALL".equalsIgnoreCase(platformFilter);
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
        var spec = jdbcClient.sql(sql);
        if (filterPlatform) {
            spec = spec.param("platform", platformFilter.toUpperCase());
        }
        return spec.query(this::mapTicket).list();
    }

    public Optional<ExceptionTicketDto> findTicketByIdempotencyKey(String idempotencyKey) {
        String sql = """
                SELECT id, ticket_no, order_no, platform, ticket_type, title, summary,
                       thread_id, diagnosis_summary, recommended_action_json,
                       estimated_saving_usd, approval_status, idempotency_key, approved_by, resolved_ms
                FROM oms_exception_ticket
                WHERE idempotency_key = :idemKey
                """;
        return jdbcClient.sql(sql).param("idemKey", idempotencyKey).query(this::mapTicket).optional();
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
                .query((rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("platform_updated_at");
                    return new OrderRecord(
                            rs.getLong("id"),
                            rs.getString("order_no"),
                            rs.getString("platform"),
                            rs.getString("marketplace"),
                            rs.getString("platform_order_id"),
                            ts != null ? ts.toInstant() : Instant.now(),
                            rs.getString("dest_country"),
                            rs.getString("dest_zip"),
                            rs.getString("dest_zone"),
                            rs.getObject("assigned_warehouse_id", Long.class),
                            rs.getString("warehouse_code"),
                            rs.getString("carrier_code"),
                            rs.getBigDecimal("shipping_fee_usd"),
                            rs.getBigDecimal("order_amount_usd"),
                            rs.getString("status"),
                            rs.getString("exception_type"),
                            rs.getInt("version"));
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
                .query((rs, rowNum) -> new OrderItemDto(
                        rs.getLong("id"),
                        rs.getString("local_sku"),
                        rs.getString("platform_sku"),
                        rs.getInt("qty"),
                        rs.getBigDecimal("weight_kg"),
                        rs.getBigDecimal("length_cm"),
                        rs.getBigDecimal("width_cm"),
                        rs.getBigDecimal("height_cm"),
                        rs.getBigDecimal("unit_price_usd"),
                        rs.getBigDecimal("unit_cost_usd")))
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
                WHERE i.local_sku IN (:skus)
                ORDER BY i.local_sku, i.warehouse_id
                """;
        return jdbcClient.sql(sql)
                .param("skus", localSkus)
                .query((rs, rowNum) -> new WarehouseStockView(
                        rs.getLong("warehouse_id"),
                        rs.getString("warehouse_code"),
                        rs.getString("warehouse_name"),
                        rs.getString("local_sku"),
                        rs.getInt("available_qty"),
                        rs.getInt("reserved_qty"),
                        rs.getInt("in_transit_qty"),
                        rs.getInt("age_days")))
                .list();
    }

    public Optional<Long> findWarehouseIdByCode(String warehouseCode) {
        return jdbcClient.sql("SELECT id FROM wms_warehouse WHERE warehouse_code = :code")
                .param("code", warehouseCode)
                .query(Long.class)
                .optional();
    }

    public int reserveInventory(Long warehouseId, String localSku, int qty) {
        String sql = """
                UPDATE wms_inventory
                SET available_qty = available_qty - :qty,
                    reserved_qty = reserved_qty + :qty,
                    version = version + 1
                WHERE warehouse_id = :whId
                  AND local_sku = :sku
                  AND available_qty >= :qty
                """;
        return jdbcClient.sql(sql)
                .param("qty", qty)
                .param("whId", warehouseId)
                .param("sku", localSku)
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
                SET assigned_warehouse_id = :whId,
                    carrier_code = :carrier,
                    shipping_fee_usd = :fee,
                    status = 'ALLOCATED',
                    exception_type = NULL,
                    version = version + 1
                WHERE id = :orderId AND version = :version
                """;
        return jdbcClient.sql(sql)
                .param("whId", targetWarehouseId)
                .param("carrier", targetCarrierCode)
                .param("fee", newShippingFeeUsd)
                .param("orderId", orderId)
                .param("version", expectedVersion)
                .update();
    }

    public void markTicketExecuted(String ticketNo, String idempotencyKey, String approvedBy, BigDecimal savedUsd) {
        String sql = """
                UPDATE oms_exception_ticket
                SET approval_status = 'EXECUTED',
                    idempotency_key = :idemKey,
                    approved_by = :approvedBy,
                    estimated_saving_usd = :savedUsd
                WHERE ticket_no = :ticketNo
                """;
        jdbcClient.sql(sql)
                .param("idemKey", idempotencyKey)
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
        jdbcClient.sql("UPDATE oms_order_item SET local_sku = :localSku WHERE order_id = :orderId AND platform_sku = :platformSku")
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

    public double calculateMappingCoveragePct() {
        Integer total = jdbcClient.sql("SELECT COUNT(*) FROM platform_sku_mapping").query(Integer.class).single();
        if (total == null || total == 0) {
            return 100.0;
        }
        Integer mapped = jdbcClient.sql("SELECT COUNT(*) FROM platform_sku_mapping WHERE mapping_status = 'MAPPED'")
                .query(Integer.class)
                .single();
        return Math.round(((mapped != null ? mapped : 0) * 1000.0) / total) / 10.0;
    }

    private ExceptionTicketDto mapTicket(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new ExceptionTicketDto(
                rs.getLong("id"),
                rs.getString("ticket_no"),
                rs.getString("order_no"),
                rs.getString("platform"),
                rs.getString("ticket_type"),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getString("thread_id"),
                rs.getString("diagnosis_summary"),
                rs.getString("recommended_action_json"),
                rs.getBigDecimal("estimated_saving_usd"),
                rs.getString("approval_status"),
                rs.getString("idempotency_key"),
                rs.getString("approved_by"),
                rs.getObject("resolved_ms", Integer.class));
    }
}
