package com.etrace.domain.port;

import com.etrace.domain.model.RiskAcknowledgement;

import java.util.Optional;

/**
 * 风险知情确认持久化端口。
 */
public interface RiskAcknowledgementRepository {

    Optional<RiskAcknowledgement> findByOrderId(String orderId);

    RiskAcknowledgement save(RiskAcknowledgement ack);
}
