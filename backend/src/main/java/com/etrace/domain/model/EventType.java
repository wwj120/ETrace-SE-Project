package com.etrace.domain.model;

/**
 * 监管链审计事件类型枚举。
 */
public enum EventType {
    ORDER_SCHEDULED,
    ORDER_ASSIGNED,
    RISK_ACKNOWLEDGED,
    COLLECTED,
    REJECTED,
    AT_STATION,
    OUTBOUND,
    RECEIVED_BY_RECYCLER,
    CERTIFIED,
    EXCEPTION,
    EXCEPTION_RESOLVED,
    CANCELLED
}
