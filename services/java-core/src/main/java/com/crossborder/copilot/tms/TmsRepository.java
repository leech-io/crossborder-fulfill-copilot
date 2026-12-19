package com.crossborder.copilot.tms;

import com.crossborder.copilot.tms.TmsDtos.CarrierRateRule;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class TmsRepository {

    private final JdbcClient jdbcClient;

    public TmsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<CarrierRateRule> findRates(String originWarehouseCode, String destZone, BigDecimal weightKg) {
        String sql = """
                SELECT id, carrier_code, origin_warehouse_code, dest_zone,
                       weight_min_kg, weight_max_kg, base_fee_usd, max_length_cm,
                       oversize_surcharge_usd, remote_zip_prefix, remote_surcharge_usd, transit_days
                FROM tms_carrier_rate
                WHERE origin_warehouse_code = :origin
                  AND dest_zone = :zone
                  AND :weight BETWEEN weight_min_kg AND weight_max_kg
                ORDER BY carrier_code
                """;
        return jdbcClient.sql(sql)
                .param("origin", originWarehouseCode)
                .param("zone", destZone)
                .param("weight", weightKg)
                .query((rs, rowNum) -> new CarrierRateRule(
                        rs.getLong("id"),
                        rs.getString("carrier_code"),
                        rs.getString("origin_warehouse_code"),
                        rs.getString("dest_zone"),
                        rs.getBigDecimal("weight_min_kg"),
                        rs.getBigDecimal("weight_max_kg"),
                        rs.getBigDecimal("base_fee_usd"),
                        rs.getBigDecimal("max_length_cm"),
                        rs.getBigDecimal("oversize_surcharge_usd"),
                        rs.getString("remote_zip_prefix"),
                        rs.getBigDecimal("remote_surcharge_usd"),
                        rs.getInt("transit_days")))
                .list();
    }
}
