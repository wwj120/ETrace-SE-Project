package com.etrace.infrastructure.ledger;

import com.etrace.domain.model.*;
import com.etrace.infrastructure.repository.SysUserRepository;
import org.springframework.stereotype.Component;
import java.time.ZoneId;
import java.util.List;

@Component
public record DomainLedger(com.etrace.domain.CustodyLedger ledger, SysUserRepository users)
        implements com.etrace.domain.port.CustodyLedger {
    public CustodyEventDraft append(CustodyEventDraft d) {
        ledger.append(Long.valueOf(d.orderId()), d.eventType().name(),
                d.fromStatus() == null ? "" : d.fromStatus().name(), d.toStatus().name(),
                Long.valueOf(d.actorId()), null, d.note());
        return d;
    }

    public List<CustodyEventDraft> listByOrder(String id) {
        return ledger.listByOrder(Long.valueOf(id)).stream().map(e -> new CustodyEventDraft(id,
                EventType.valueOf(e.getEventType()),
                e.getFromStatus().isBlank() ? null : OrderStatus.valueOf(e.getFromStatus()),
                OrderStatus.valueOf(e.getToStatus()), e.getActorId().toString(),
                Role.valueOf(users.findById(e.getActorId()).orElseThrow().getRole()),
                e.getNote(), e.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant())).toList();
    }
}
