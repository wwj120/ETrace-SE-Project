package com.etrace.domain.service;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.ErrorCode;
import com.etrace.domain.model.Order;
import com.etrace.domain.port.RiskAcknowledgementRepository;

import java.util.Objects;

/**
 * 领域层高风险含数据设备门禁（亮点②核心，INV-2）。
 * 职责边界：仅校验 HIGH 风险品类的 RiskAcknowledgement，不校验 residentConfirmedAt。
 */
public class RiskGate {

    private final RiskAcknowledgementRepository riskAckRepo;

    public RiskGate(RiskAcknowledgementRepository riskAckRepo) {
        this.riskAckRepo = Objects.requireNonNull(riskAckRepo, "riskAckRepo must not be null");
    }

    public void assertRiskAcked(Order order) {
        Objects.requireNonNull(order, "order must not be null");
        if (!order.hasHighRiskItem()) {
            return;
        }
        boolean acked = riskAckRepo.findByOrderId(order.getId()).isPresent();
        if (!acked) {
            throw new DomainException(
                    ErrorCode.RISK_GATE_BLOCKED,
                    "订单包含高风险含数据设备，居民完成风险知情确认前禁止揽收",
                    order.getId()
            );
        }
    }
}
