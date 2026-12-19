package com.crossborder.copilot.tms;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public final class TmsDtos {

    private TmsDtos() {}

    public record CarrierRateRule(
            Long id,
            String carrierCode,
            String originWarehouseCode,
            String destZone,
            BigDecimal weightMinKg,
            BigDecimal weightMaxKg,
            BigDecimal baseFeeUsd,
            BigDecimal maxLengthCm,
            BigDecimal oversizeSurchargeUsd,
            String remoteZipPrefix,
            BigDecimal remoteSurchargeUsd,
            int transitDays) {}

    public record RateCompareRequest(
            @NotBlank String originWarehouseCode,
            @NotBlank String destZone,
            @NotBlank String destZip,
            @NotNull @DecimalMin("0.01") BigDecimal weightKg,
            @NotNull @DecimalMin("0.1") BigDecimal longestSideCm,
            String currentCarrierCode) {}

    public record ChannelQuote(
            String carrierCode,
            String originWarehouseCode,
            BigDecimal baseFeeUsd,
            BigDecimal oversizeSurchargeUsd,
            BigDecimal remoteSurchargeUsd,
            BigDecimal totalFeeUsd,
            int transitDays,
            boolean recommended,
            String explanation) {}

    public record RateCompareResponse(
            String originWarehouseCode,
            String destZone,
            String destZip,
            BigDecimal currentFeeUsd,
            ChannelQuote recommendedChannel,
            BigDecimal estimatedSavingUsd,
            BigDecimal savingPercent,
            List<ChannelQuote> quotes) {}

    public record SplitVsConsolidateRequest(
            @NotBlank String primaryWarehouseCode,
            @NotBlank String fallbackWarehouseCode,
            @NotBlank String destZone,
            @NotBlank String destZip,
            @NotNull BigDecimal item1WeightKg,
            @NotNull BigDecimal item2WeightKg,
            @NotNull BigDecimal longestSideCm) {}

    public record SplitVsConsolidateResponse(
            BigDecimal splitTotalFeeUsd,
            BigDecimal consolidatedTotalFeeUsd,
            String recommendedStrategy,
            String recommendedWarehouseCode,
            BigDecimal estimatedSavingUsd,
            String explanation) {}
}
