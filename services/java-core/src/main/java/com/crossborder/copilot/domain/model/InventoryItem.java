package com.crossborder.copilot.domain.model;

import com.crossborder.copilot.interfaces.dto.WmsDtos.InventorySnapshot;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * DDD 领域层 · 海外仓库存实体（JDK 21 不可变充血 record 模型）。
 *
 * <p>封装单仓单 SKU 的可售天数（DOS）、超龄红线判定（>180 天）、超龄月仓储费估算与清仓净回款估算。
 */
public record InventoryItem(InventorySnapshot snapshot) {

    public static final int AGED_INVENTORY_THRESHOLD_DAYS = 180;
    private static final BigDecimal AGED_STORAGE_MULTIPLIER = new BigDecimal("3.5");
    private static final BigDecimal LIQUIDATION_RECOVERY_RATIO = new BigDecimal("0.60");

    public InventoryItem {
        Objects.requireNonNull(snapshot, "inventory snapshot must not be null");
    }

    public BigDecimal calculateDaysOfSupply() {
        if (snapshot.averageDailySales().compareTo(BigDecimal.ZERO) <= 0) {
            return new BigDecimal("999.00");
        }
        return BigDecimal.valueOf(snapshot.availableQuantity())
                .divide(snapshot.averageDailySales(), 2, RoundingMode.HALF_UP);
    }

    public boolean isAgedOverThreshold() {
        return snapshot.ageDays() > AGED_INVENTORY_THRESHOLD_DAYS;
    }

    public BigDecimal estimateMonthlyAgedStorageFeeUsd() {
        return snapshot.unitCubicMeters()
                .multiply(BigDecimal.valueOf(snapshot.availableQuantity()))
                .multiply(snapshot.dailyStorageRatePerCubicMeter())
                .multiply(new BigDecimal("30"))
                .multiply(AGED_STORAGE_MULTIPLIER)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal estimateLiquidationNetRecoveryUsd() {
        return snapshot.unitCostUsd()
                .multiply(BigDecimal.valueOf(snapshot.availableQuantity()))
                .multiply(LIQUIDATION_RECOVERY_RATIO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public int currentPipelineUnits() {
        return snapshot.availableQuantity() + snapshot.inTransitQuantity();
    }
}
