package com.etrace.infrastructure.ledger;

import com.etrace.domain.CustodyLedger;
import com.etrace.infrastructure.entity.CustodyEvent;
import com.etrace.infrastructure.repository.CustodyEventRepository;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CustodyLedgerImpl implements CustodyLedger {

    private final CustodyEventRepository repo;

    public CustodyLedgerImpl(CustodyEventRepository repo) {
        this.repo = repo;
    }

    @Override
    public CustodyEvent append(Long orderId, String eventType, String fromStatus, String toStatus,
                               Long actorId, String evidenceRef, String note) {
        CustodyEvent e = new CustodyEvent();
        e.setOrderId(orderId);
        e.setEventType(eventType);
        e.setFromStatus(fromStatus);
        e.setToStatus(toStatus);
        e.setActorId(actorId);
        e.setEvidenceRef(evidenceRef);
        e.setNote(note);
        return repo.save(e);
    }

    @Override
    public List<CustodyEvent> listByOrder(Long orderId) {
        return repo.findByOrderIdOrderByCreatedAtAscIdAsc(orderId);
    }
}