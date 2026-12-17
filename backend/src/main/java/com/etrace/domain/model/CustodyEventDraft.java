package com.etrace.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * 只追加监管链事件草稿（由 OrderFSM / CollectApp 生成并写入 CustodyLedger）。
 */
public record CustodyEventDraft(
        String orderId,
        EventType eventType,
        OrderStatus fromStatus,
        OrderStatus toStatus,
        String actorId,
        Role actorRole,
        String note,
        Instant occurredAt
) {
    public CustodyEventDraft {
        Objects.requireNonNull(orderId, "orderId must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        Objects.requireNonNull(toStatus, "toStatus must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    }
}
