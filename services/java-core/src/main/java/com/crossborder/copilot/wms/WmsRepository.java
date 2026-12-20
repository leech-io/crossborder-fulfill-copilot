package com.crossborder.copilot.wms;

import com.crossborder.copilot.wms.WmsDtos.InventorySnapshot;
import com.crossborder.copilot.wms.WmsDtos.ReplenishmentRecommendation;
import com.crossborder.copilot.wms.WmsDtos.SkuFinancialProfile;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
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
                WHERE w.warehouse_code = :warehouseCode AND i.local_sku = :localSku
                """;
        return jdbcClient.sql(sql)
                .param("warehouseCode", warehouseCode)
                .param("localSku", localSku)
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
                WHERE local_sku = :localSku
                LIMIT 1
                """;
        return jdbcClient.sql(sql)
                .param("localSku", localSku)
                .query((resultSet, rowNum) -> {
                    BigDecimal marginPercent = resultSet.getBigDecimal("net_margin_pct");
                    BigDecimal returnPercent = resultSet.getBigDecimal("return_rate_pct");
                    BigDecimal unitProfit = marginPercent.compareTo(BigDecimal.ZERO) < 0
                            ? new BigDecimal("-3.20")
                            : new BigDecimal("18.50");
                    return new SkuFinancialProfile(
                            resultSet.getString("local_sku"), marginPercent, returnPercent, unitProfit);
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
                ORDER BY FIELD(p.risk_level, 'NEGATIVE_MARGIN_BLOCKED', 'OUT_OF_STOCK_HIGH', 'AGED', 'HEALTHY'),
                         p.days_of_supply ASC
                """;
        return jdbcClient.sql(sql)
                .query((resultSet, rowNum) -> new ReplenishmentRecommendation(
                        resultSet.getString("warehouse_code"),
                        resultSet.getString("warehouse_name"),
                        resultSet.getString("local_sku"),
                        resultSet.getString("sku_name"),
                        resultSet.getString("risk_level"),
                        resultSet.getBigDecimal("days_of_supply"),
                        resultSet.getBigDecimal("net_margin_pct"),
                        resultSet.getBigDecimal("return_rate_pct"),
                        resultSet.getInt("available_qty"),
                        resultSet.getBigDecimal("avg_daily_sales"),
                        resultSet.getInt("age_days"),
                        resultSet.getInt("suggested_air_qty"),
                        resultSet.getInt("suggested_sea_qty"),
                        resultSet.getBigDecimal("est_cost_usd"),
                        resultSet.getBigDecimal("est_saving_or_loss_usd"),
                        resultSet.getString("rationale"),
                        resultSet.getString("status")))
                .list();
    }

    private InventorySnapshot mapSnapshot(ResultSet resultSet, int rowNum) throws SQLException {
        return new InventorySnapshot(
                resultSet.getLong("id"),
                resultSet.getLong("warehouse_id"),
                resultSet.getString("warehouse_code"),
                resultSet.getString("warehouse_name"),
                resultSet.getString("country"),
                resultSet.getInt("sea_lead_days"),
                resultSet.getInt("air_lead_days"),
                resultSet.getBigDecimal("daily_storage_rate_cbm"),
                resultSet.getString("local_sku"),
                resultSet.getString("sku_name"),
                resultSet.getString("category"),
                resultSet.getInt("available_qty"),
                resultSet.getInt("reserved_qty"),
                resultSet.getInt("in_transit_qty"),
                resultSet.getBigDecimal("avg_daily_sales"),
                resultSet.getInt("age_days"),
                resultSet.getInt("safety_stock_days"),
                resultSet.getBigDecimal("unit_cost_usd"),
                resultSet.getBigDecimal("unit_cbm"),
                resultSet.getInt("version"));
    }
}
