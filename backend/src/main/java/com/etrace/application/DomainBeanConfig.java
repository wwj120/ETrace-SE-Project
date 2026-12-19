package com.etrace.application;

import com.etrace.domain.port.CustodyLedger;
import com.etrace.domain.port.OrderRepository;
import com.etrace.domain.port.RiskAcknowledgementRepository;
import com.etrace.domain.port.SlotCapacityPort;
import com.etrace.domain.service.OrderFSM;
import com.etrace.domain.service.RiskGate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 领域服务装配配置：保持 domain/ 零 Spring 侵入，同时为 application/ 层提供 Bean 注入。
 */
@Configuration
@ConditionalOnBean(RiskAcknowledgementRepository.class)
public class DomainBeanConfig {

    @Bean("domainRiskGate")
    public RiskGate riskGate(RiskAcknowledgementRepository riskAckRepo) {
        return new RiskGate(riskAckRepo);
    }

    @Bean("domainOrderFSM")
    public OrderFSM orderFSM(RiskGate riskGate) {
        return new OrderFSM(riskGate);
    }

    @Bean
    @ConditionalOnBean({OrderRepository.class, CustodyLedger.class, SlotCapacityPort.class})
    public CollectApp collectApp(OrderRepository orderRepo, RiskAcknowledgementRepository riskAckRepo,
                                 CustodyLedger ledger, SlotCapacityPort slotCapacityPort, OrderFSM orderFSM) {
        return new CollectApp(orderRepo, riskAckRepo, ledger, slotCapacityPort, orderFSM);
    }
}
