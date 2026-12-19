package com.etrace.domain;

import com.etrace.infrastructure.entity.CustodyEvent;

import java.util.List;

public interface CustodyLedger {
    CustodyEvent append(Long orderId, String eventType, String fromStatus, String toStatus,
                         Long actorId, String evidenceRef, String note);
    List<CustodyEvent> listByOrder(Long orderId);
}