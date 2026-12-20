package com.crossborder.copilot.service.impl;

import com.crossborder.copilot.common.DomainException;
import com.crossborder.copilot.dto.TmsDtos.CarrierRateRule;
import com.crossborder.copilot.dto.TmsDtos.ChannelQuote;
import com.crossborder.copilot.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.dto.TmsDtos.SplitVsConsolidateResponse;
import com.crossborder.copilot.mapper.TmsMapper;
import com.crossborder.copilot.service.TmsRateEngineService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TmsRateEngineServiceImpl implements TmsRateEngineService {

    private static final Logger log = LoggerFactory.getLogger(TmsRateEngineServiceImpl.class);

    private final TmsMapper tmsMapper;

    public TmsRateEngineServiceImpl(TmsMapper tmsMapper) {
        this.tmsMapper = tmsMapper;
    }

    @Override
    @Transactional(readOnly = true)
    public RateCompareResponse compareChannels(RateCompareRequest request) {
        List<CarrierRateRule> rules = tmsMapper.findRates(
                request.originWarehouseCode(), request.destinationZone(), request.weightKg());
        if (rules.isEmpty()) {
            throw DomainException.notFound(
                    "No carrier rates configured for origin=" + request.originWarehouseCode()
                            + ", zone=" + request.destinationZone() + ", weightKg=" + request.weightKg());
        }

        List<ChannelQuote> rawQuotes = rules.stream()
                .map(rule -> evaluateQuote(rule, request.destinationZip(), request.longestSideCm(), false))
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

        log.info("tms_compare origin={} zone={} zip={} current={} best={} saving={}",
                request.originWarehouseCode(), request.destinationZone(), request.destinationZip(),
                currentFee, recommended.carrierCode(), saving);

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

    @Override
    @Transactional(readOnly = true)
    public SplitVsConsolidateResponse compareSplitVsConsolidate(SplitVsConsolidateRequest request) {
        BigDecimal splitPart1 = lowestFee(
                request.primaryWarehouseCode(), request.destinationZone(),
                request.destinationZip(), request.item1WeightKg(), request.longestSideCm());
        BigDecimal splitPart2 = lowestFee(
                request.fallbackWarehouseCode(), request.destinationZone(),
                request.destinationZip(), request.item2WeightKg(), request.longestSideCm());
        BigDecimal splitTotal = splitPart1.add(splitPart2).setScale(2, RoundingMode.HALF_UP);

        BigDecimal totalWeight = request.item1WeightKg().add(request.item2WeightKg());
        BigDecimal consolidatedTotal = lowestFee(
                request.fallbackWarehouseCode(), request.destinationZone(),
                request.destinationZip(), totalWeight, request.longestSideCm()).setScale(2, RoundingMode.HALF_UP);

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
            String originWarehouseCode,
            String destinationZone,
            String destinationZip,
            BigDecimal weightKg,
            BigDecimal longestSideCm) {
        List<CarrierRateRule> rules = tmsMapper.findRates(originWarehouseCode, destinationZone, weightKg);
        if (rules.isEmpty()) {
            throw DomainException.notFound(
                    "No carrier rate for " + originWarehouseCode + " -> " + destinationZone + " (" + weightKg + "kg)");
        }
        return rules.stream()
                .map(rule -> evaluateQuote(rule, destinationZip, longestSideCm, false).totalFeeUsd())
                .min(Comparator.naturalOrder())
                .orElseThrow();
    }

    private ChannelQuote evaluateQuote(
            CarrierRateRule rule, String destinationZip, BigDecimal longestSideCm, boolean recommended) {
        boolean oversize = longestSideCm.compareTo(rule.maxLengthCm()) > 0;
        BigDecimal oversizeFee = oversize ? rule.oversizeSurchargeUsd() : BigDecimal.ZERO;

        boolean remote = rule.remoteZipPrefix() != null
                && !rule.remoteZipPrefix().isBlank()
                && destinationZip != null
                && destinationZip.startsWith(rule.remoteZipPrefix());
        BigDecimal remoteFee = remote ? rule.remoteSurchargeUsd() : BigDecimal.ZERO;

        BigDecimal total = rule.baseFeeUsd().add(oversizeFee).add(remoteFee).setScale(2, RoundingMode.HALF_UP);
        StringBuilder note = new StringBuilder();
        note.append("基础运费 $").append(rule.baseFeeUsd().setScale(2, RoundingMode.HALF_UP));
        if (oversize) {
            note.append(" + 超长费(>")
                    .append(rule.maxLengthCm().stripTrailingZeros().toPlainString())
                    .append("cm) $").append(oversizeFee.setScale(2, RoundingMode.HALF_UP));
        } else {
            note.append("（单边≤")
                    .append(rule.maxLengthCm().stripTrailingZeros().toPlainString())
                    .append("cm 免超长费）");
        }
        if (remote) {
            note.append(" + 偏远邮编(").append(rule.remoteZipPrefix()).append("xx) $")
                    .append(remoteFee.setScale(2, RoundingMode.HALF_UP));
        }
        note.append(" · 预计 ").append(rule.transitDays()).append(" 工作日达");

        return new ChannelQuote(
                rule.carrierCode(),
                rule.originWarehouseCode(),
                rule.baseFeeUsd().setScale(2, RoundingMode.HALF_UP),
                oversizeFee.setScale(2, RoundingMode.HALF_UP),
                remoteFee.setScale(2, RoundingMode.HALF_UP),
                total,
                rule.transitDays(),
                recommended,
                note.toString());
    }
}
