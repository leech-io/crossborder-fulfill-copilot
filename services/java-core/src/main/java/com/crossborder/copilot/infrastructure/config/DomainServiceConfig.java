package com.crossborder.copilot.infrastructure.config;

import com.crossborder.copilot.domain.service.FreightPricingDomainService;
import com.crossborder.copilot.domain.service.ReplenishmentDomainService;
import com.crossborder.copilot.domain.service.UpstreamOrderGuardDomainService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * DDD 基础设施层 · 领域服务装配配置。
 *
 * <p>通过外部 @Configuration 将纯 Java 领域服务注册为 Spring Bean，
 * 使 domain/ 包保持 100% 零 Spring 注解侵入，符合六边形/DDD 依赖倒置最佳实践。
 */
@Configuration
public class DomainServiceConfig {

    @Bean
    public ReplenishmentDomainService replenishmentDomainService() {
        return new ReplenishmentDomainService();
    }

    @Bean
    public FreightPricingDomainService freightPricingDomainService() {
        return new FreightPricingDomainService();
    }

    @Bean
    public UpstreamOrderGuardDomainService upstreamOrderGuardDomainService() {
        return new UpstreamOrderGuardDomainService();
    }
}
