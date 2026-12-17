package com.etrace.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * 高风险含数据设备风险知情确认记录（BR-04）。
 */
public record RiskAcknowledgement(
        String orderId,
        String residentId,
        AckMethod method,
        String textVersion,
        Instant acknowledgedAt
) {
    public RiskAcknowledgement {
        Objects.requireNonNull(orderId, "orderId must not be null");
        Objects.requireNonNull(residentId, "residentId must not be null");
        Objects.requireNonNull(method, "method must not be null");
        Objects.requireNonNull(textVersion, "textVersion must not be null");
        Objects.requireNonNull(acknowledgedAt, "acknowledgedAt must not be null");
    }
}
