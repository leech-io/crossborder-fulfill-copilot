package com.crossborder.copilot.domain.service;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.domain.model.CarrierRatePolicy;
import com.crossborder.copilot.interfaces.dto.TmsDtos.CarrierRateRule;
import com.crossborder.copilot.interfaces.dto.TmsDtos.ChannelQuote;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/**
 * DDD 领域服务 · TMS 多渠道比价与拆单/合并发货决策引擎（零 Spring / MyBatis 依赖）。
 */
public class FreightPricingDomainService {

    public RateCompareResponse compareChannels(RateCompareRequest request, List<CarrierRateRule> rules) {
        if (rules == null || rules.isEmpty()) {
            throw DomainException.notFound(
                    "No carrier rates configured for origin=" + request.originWarehouseCode()
                            + ", zone=" + request.destinationZone() + ", weightKg=" + request.weightKg());
        }

        List<ChannelQuote> rawQuotes = rules.stream()
                .map(CarrierRatePolicy::new)
                .map(policy -> policy.evaluateQuote(request.destinationZip(), request.longestSideCm(), false))
                .sorted(Comparator.comparing(ChannelQuote::totalFeeUsd).thenComparingInt(ChannelQuote::transitDays))
                .toList();

        ChannelQuote bestQuote = rawQuotes.getFirst();
        List<ChannelQuote> finalQuotes = rawQuotes.stream()
                .map(quote -> quote.carrierCode().equals(bestQuote.carrierCode())
                        ? new ChannelQuote(
                                quote.carrierCode(), quote.originWarehouseCode(), quote.baseFeeUsd(),
                                quote.oversizeSurchargeUsd(), quote.remoteSurchargeUsd(), quote.totalFeeUsd(),
                                quote.transitDays(), true, quote.explanation())
                        : quote)
                .toList();

        ChannelQuote recommended = finalQuotes.stream()
                .filter(ChannelQuote::recommended)
                .findFirst()
                .orElse(finalQuotes.getFirst());

        BigDecimal currentFee = finalQuotes.stream()
                .filter(quote -> request.currentCarrierCode() != null
                        && quote.carrierCode().equalsIgnoreCase(request.currentCarrierCode()))
                .map(ChannelQuote::totalFeeUsd)
                .findFirst()
                .orElse(finalQuotes.getLast().totalFeeUsd());

        BigDecimal saving = currentFee.subtract(recommended.totalFeeUsd())
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal savingPercent = currentFee.compareTo(BigDecimal.ZERO) > 0
                ? saving.multiply(new BigDecimal("100")).divide(currentFee, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        return new RateCompareResponse(
                request.originWarehouseCode(),
                request.destinationZone(),
                request.destinationZip(),
                currentFee.setScale(2, RoundingMode.HALF_UP),
                recommended,
                saving,
                savingPercent,
                List.copyOf(finalQuotes));
    }

    public SplitVsConsolidateResponse compareSplitVsConsolidate(
            SplitVsConsolidateRequest request,
            List<CarrierRateRule> primaryItem1Rules,
            List<CarrierRateRule> fallbackItem2Rules,
            List<CarrierRateRule> fallbackConsolidatedRules) {
        BigDecimal splitPart1 = lowestFee(
                primaryItem1Rules, request.destinationZip(), request.longestSideCm(),
                request.primaryWarehouseCode(), request.destinationZone(), request.item1WeightKg());
        BigDecimal splitPart2 = lowestFee(
                fallbackItem2Rules, request.destinationZip(), request.longestSideCm(),
                request.fallbackWarehouseCode(), request.destinationZone(), request.item2WeightKg());
        BigDecimal splitTotal = splitPart1.add(splitPart2).setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalWeight = request.item1WeightKg().add(request.item2WeightKg());
        BigDecimal consolidatedTotal = lowestFee(
                fallbackConsolidatedRules, request.destinationZip(), request.longestSideCm(),
                request.fallbackWarehouseCode(), request.destinationZone(), totalWeight)
                .setScale(2, RoundingMode.HALF_UP);

        boolean consolidateWins = consolidatedTotal.compareTo(splitTotal) <= 0;
        BigDecimal saving = splitTotal.subtract(consolidatedTotal).abs().setScale(2, RoundingMode.HALF_UP);
        String strategy = consolidateWins ? "CONSOLIDATE_REROUTE" : "SPLIT_SHIPMENT";
        String targetWarehouseCode = consolidateWins ? request.fallbackWarehouseCode() : request.primaryWarehouseCode();
        String explanation = consolidateWins
                ? String.format("拆单双包裹合计 $%s（%s $%s + %s $%s），整单改由 %s 合并发货仅 $%s，立省 $%s",
                        splitTotal, request.primaryWarehouseCode(), splitPart1,
                        request.fallbackWarehouseCode(), splitPart2, request.fallbackWarehouseCode(),
                        consolidatedTotal, saving)
                : String.format("拆单合计 $%s 优于整单改仓 $%s，节省 $%s", splitTotal, consolidatedTotal, saving);

        return new SplitVsConsolidateResponse(
                splitTotal, consolidatedTotal, strategy, targetWarehouseCode, saving, explanation);
    }

    private BigDecimal lowestFee(
            List<CarrierRateRule> rules,
            String destinationZip,
            BigDecimal longestSideCm,
            String originWarehouseCode,
            String destinationZone,
            BigDecimal weightKg) {
        if (rules == null || rules.isEmpty()) {
            throw DomainException.notFound(
                    "No carrier rate for " + originWarehouseCode + " -> " + destinationZone + " (" + weightKg + "kg)");
        }
        return rules.stream()
                .map(CarrierRatePolicy::new)
                .map(policy -> policy.evaluateQuote(destinationZip, longestSideCm, false).totalFeeUsd())
                .min(Comparator.naturalOrder())
                .orElseThrow();
    }
}
