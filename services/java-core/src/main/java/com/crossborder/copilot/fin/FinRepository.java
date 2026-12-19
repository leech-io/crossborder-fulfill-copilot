package com.crossborder.copilot.fin;

import com.crossborder.copilot.fin.FinDtos.SettlementEntry;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class FinRepository {

    private final JdbcClient jdbcClient;

    public FinRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public List<SettlementEntry> findOpenVariances() {
        String sql = """
                SELECT id, settlement_id, transaction_id, platform, marketplace, order_no,
                       local_sku, fee_type, currency, amount_original, fx_rate_to_usd,
                       amount_usd, expected_usd, variance_usd, reconcile_status,
                       variance_reason, settled_at
                FROM fin_platform_settlement
                WHERE reconcile_status = 'VARIANCE_OPEN'
                ORDER BY variance_usd ASC
                """;
        return jdbcClient.sql(sql)
                .query((rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("settled_at");
                    return new SettlementEntry(
                            rs.getLong("id"),
                            rs.getString("settlement_id"),
                            rs.getString("transaction_id"),
                            rs.getString("platform"),
                            rs.getString("marketplace"),
                            rs.getString("order_no"),
                            rs.getString("local_sku"),
                            rs.getString("fee_type"),
                            rs.getString("currency"),
                            rs.getBigDecimal("amount_original"),
                            rs.getBigDecimal("fx_rate_to_usd"),
                            rs.getBigDecimal("amount_usd"),
                            rs.getBigDecimal("expected_usd"),
                            rs.getBigDecimal("variance_usd"),
                            rs.getString("reconcile_status"),
                            rs.getString("variance_reason"),
                            ts != null ? ts.toInstant() : Instant.now());
                })
                .list();
    }
}
