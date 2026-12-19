package com.crossborder.copilot.wms;

import com.crossborder.copilot.wms.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.wms.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.wms.WmsDtos.SkuFinancialProfile;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class WmsRepository {

    private final JdbcClient jdbcClient;

    public WmsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public Optional<InventorySnapshot> findInventory(String warehouseCode, String localSku) {
        String sql = """
                SELECT i.id, i.warehouse_id, w.warehouse_code, w.name AS warehouse_name, w.country,
                       w.sea_lead_days, w.air_lead_days, w.daily_storage_rate_cbm,
                       i.local_sku, i.sku_name, i.category, i.available_qty, i.reserved_qty,
                       i.in_transit_qty, i.avg_daily_sales, i.age_days, i.safety_stock_days,
                       i.unit_cost_usd, i.unit_cbm, i.version
                FROM wms_inventory i
                JOIN wms_warehouse w ON w.id = i.warehouse_id
                WHERE w.warehouse_code = :whCode AND i.local_sku = :sku
                """;
        return jdbcClient.sql(sql)
                .param("whCode", warehouseCode)
                .param("sku", localSku)
                .query(this::mapSnapshot)
                .optional();
    }

    public List<InventorySnapshot> findAllInventory() {
        String sql = """
                SELECT i.id, i.warehouse_id, w.warehouse_code, w.name AS warehouse_name, w.country,
                       w.sea_lead_days, w.air_lead_days, w.daily_storage_rate_cbm,
                       i.local_sku, i.sku_name, i.category, i.available_qty, i.reserved_qty,
                       i.in_transit_qty, i.avg_daily_sales, i.age_days, i.safety_stock_days,
                       i.unit_cost_usd, i.unit_cbm, i.version
                FROM wms_inventory i
                JOIN wms_warehouse w ON w.id = i.warehouse_id
                ORDER BY i.warehouse_id, i.local_sku
                """;
        return jdbcClient.sql(sql).query(this::mapSnapshot).list();
    }

    public Optional<SkuFinancialProfile> findSkuFinancialProfile(String localSku) {
        String sql = """
                SELECT local_sku, net_margin_pct, return_rate_pct, est_saving_or_loss_usd
                FROM wms_replenishment_plan
                WHERE local_sku = :sku
                LIMIT 1
                """;
        return jdbcClient.sql(sql)
                .param("sku", localSku)
                .query((rs, rowNum) -> {
                    BigDecimal marginPct = rs.getBigDecimal("net_margin_pct");
                    BigDecimal returnPct = rs.getBigDecimal("return_rate_pct");
                    BigDecimal unitProfit = marginPct.compareTo(BigDecimal.ZERO) < 0
                            ? new BigDecimal("-3.20")
                            : new BigDecimal("18.50");
                    return new SkuFinancialProfile(rs.getString("local_sku"), marginPct, returnPct, unitProfit);
                })
                .optional();
    }

    public List<ReplenishmentRecommendation> findReplenishmentPlans() {
        String sql = """
                SELECT w.warehouse_code, w.name AS warehouse_name, p.local_sku, i.sku_name,
                       p.risk_level, p.days_of_supply, p.net_margin_pct, p.return_rate_pct,
                       i.available_qty, i.avg_daily_sales, i.age_days,
                       p.suggested_air_qty, p.suggested_sea_qty, p.est_cost_usd,
                       p.est_saving_or_loss_usd, p.rationale, p.status
                FROM wms_replenishment_plan p
                JOIN wms_warehouse w ON w.id = p.warehouse_id
                JOIN wms_inventory i ON i.warehouse_id = p.warehouse_id AND i.local_sku = p.local_sku
                ORDER BY FIELD(p.risk_level, 'NEGATIVE_MARGIN_BLOCKED', 'STOCKOUT_HIGH', 'OVERAGED', 'HEALTHY'), p.days_of_supply ASC
                """;
        return jdbcClient.sql(sql)
                .query((rs, rowNum) -> new ReplenishmentRecommendation(
                        rs.getString("warehouse_code"),
                        rs.getString("warehouse_name"),
                        rs.getString("local_sku"),
                        rs.getString("sku_name"),
                        rs.getString("risk_level"),
                        rs.getBigDecimal("days_of_supply"),
                        rs.getBigDecimal("net_margin_pct"),
                        rs.getBigDecimal("return_rate_pct"),
                        rs.getInt("available_qty"),
                        rs.getBigDecimal("avg_daily_sales"),
                        rs.getInt("age_days"),
                        rs.getInt("suggested_air_qty"),
                        rs.getInt("suggested_sea_qty"),
                        rs.getBigDecimal("est_cost_usd"),
                        rs.getBigDecimal("est_saving_or_loss_usd"),
                        rs.getString("rationale"),
                        rs.getString("status")))
                .list();
    }

    private InventorySnapshot mapSnapshot(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new InventorySnapshot(
                rs.getLong("id"),
                rs.getLong("warehouse_id"),
                rs.getString("warehouse_code"),
                rs.getString("warehouse_name"),
                rs.getString("country"),
                rs.getInt("sea_lead_days"),
                rs.getInt("air_lead_days"),
                rs.getBigDecimal("daily_storage_rate_cbm"),
                rs.getString("local_sku"),
                rs.getString("sku_name"),
                rs.getString("category"),
                rs.getInt("available_qty"),
                rs.getInt("reserved_qty"),
                rs.getInt("in_transit_qty"),
                rs.getBigDecimal("avg_daily_sales"),
                rs.getInt("age_days"),
                rs.getInt("safety_stock_days"),
                rs.getBigDecimal("unit_cost_usd"),
                rs.getBigDecimal("unit_cbm"),
                rs.getInt("version"));
    }
}
