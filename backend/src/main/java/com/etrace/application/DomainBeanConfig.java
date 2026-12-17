package com.etrace.application;

import com.etrace.domain.port.RiskAcknowledgementRepository;
import com.etrace.domain.service.OrderFSM;
import com.etrace.domain.service.RiskGate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 领域服务装配配置：保持 domain/ 零 Spring 侵入，同时为 application/ 层提供 Bean 注入。
 */
@Configuration
public class DomainBeanConfig {

    @Bean
    public RiskGate riskGate(RiskAcknowledgementRepository riskAckRepo) {
        return new RiskGate(riskAckRepo);
    }

    @Bean
    public OrderFSM orderFSM(RiskGate riskGate) {
        return new OrderFSM(riskGate);
    }
}
