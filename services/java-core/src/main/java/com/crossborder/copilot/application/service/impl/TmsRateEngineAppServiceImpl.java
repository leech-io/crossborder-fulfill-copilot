package com.crossborder.copilot.application.service.impl;

import com.crossborder.copilot.application.service.TmsRateEngineAppService;
import com.crossborder.copilot.domain.repository.TmsRateRepository;
import com.crossborder.copilot.domain.service.FreightPricingDomainService;
import com.crossborder.copilot.interfaces.dto.TmsDtos.CarrierRateRule;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.RateCompareResponse;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateRequest;
import com.crossborder.copilot.interfaces.dto.TmsDtos.SplitVsConsolidateResponse;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DDD 应用层实现 · TMS 尾程比价编排（费率加载走 TmsRateRepository，算账决策走 FreightPricingDomainService）。
 */
@Service
public class TmsRateEngineAppServiceImpl implements TmsRateEngineAppService {

    private static final Logger log = LoggerFactory.getLogger(TmsRateEngineAppServiceImpl.class);

    private final TmsRateRepository tmsRateRepository;
    private final FreightPricingDomainService freightPricingDomainService;

    public TmsRateEngineAppServiceImpl(
            TmsRateRepository tmsRateRepository,
            FreightPricingDomainService freightPricingDomainService) {
        this.tmsRateRepository = tmsRateRepository;
        this.freightPricingDomainService = freightPricingDomainService;
    }

    @Override
    @Transactional(readOnly = true)
    public RateCompareResponse compareChannels(RateCompareRequest request) {
        List<CarrierRateRule> rules = tmsRateRepository.findRates(
                request.originWarehouseCode(), request.destinationZone(), request.weightKg());
        RateCompareResponse response = freightPricingDomainService.compareChannels(request, rules);

        log.info("tms_compare origin={} zone={} zip={} current={} best={} saving={}",
                request.originWarehouseCode(), request.destinationZone(), request.destinationZip(),
                response.currentFeeUsd(), response.recommendedChannel().carrierCode(), response.estimatedSavingUsd());
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public SplitVsConsolidateResponse compareSplitVsConsolidate(SplitVsConsolidateRequest request) {
        List<CarrierRateRule> primaryItem1Rules = tmsRateRepository.findRates(
                request.primaryWarehouseCode(), request.destinationZone(), request.item1WeightKg());
        List<CarrierRateRule> fallbackItem2Rules = tmsRateRepository.findRates(
                request.fallbackWarehouseCode(), request.destinationZone(), request.item2WeightKg());
        BigDecimal totalWeight = request.item1WeightKg().add(request.item2WeightKg());
        List<CarrierRateRule> fallbackConsolidatedRules = tmsRateRepository.findRates(
                request.fallbackWarehouseCode(), request.destinationZone(), totalWeight);

        return freightPricingDomainService.compareSplitVsConsolidate(
                request, primaryItem1Rules, fallbackItem2Rules, fallbackConsolidatedRules);
    }
}
