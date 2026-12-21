package com.etrace.infrastructure;

import com.etrace.domain.model.AckMethod;
import com.etrace.domain.model.RiskAcknowledgement;
import com.etrace.infrastructure.repository.RiskAcknowledgementRepository;
import org.springframework.stereotype.Component;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

@Component
public record JpaRiskRecords(RiskAcknowledgementRepository records)
        implements com.etrace.domain.port.RiskAcknowledgementRepository {
    public Optional<RiskAcknowledgement> findByOrderId(String id) {
        return records.findByOrderId(Long.valueOf(id)).map(a -> new RiskAcknowledgement(id,
                a.getAcknowledgedBy().toString(), AckMethod.valueOf(a.getMethod()), a.getTextVersion(),
                a.getAcknowledgedAt().atZone(ZoneId.systemDefault()).toInstant()));
    }

    public RiskAcknowledgement save(RiskAcknowledgement ack) {
        var row = new com.etrace.infrastructure.entity.RiskAcknowledgement();
        row.setOrderId(Long.valueOf(ack.orderId()));
        row.setMethod(ack.method().name());
        row.setTextVersion(ack.textVersion());
        row.setAcknowledgedBy(Long.valueOf(ack.residentId()));
        row.setAcknowledgedAt(LocalDateTime.ofInstant(ack.acknowledgedAt(), ZoneId.systemDefault()));
        records.save(row);
        return ack;
    }
}
