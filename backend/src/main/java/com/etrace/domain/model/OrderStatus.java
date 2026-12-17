package com.etrace.domain.model;

/**
 * 回收订单状态枚举（严格 10 个状态，建单即 Scheduled，不含 Created）。
 */
public enum OrderStatus {
    Scheduled,
    Assigned,
    Collected,
    AtStation,
    Outbound,
    ReceivedByRecycler,
    Certified,
    Cancelled,
    Rejected,
    Exception;

    public boolean isTerminal() {
        return this == Cancelled || this == Rejected || this == Certified;
    }

    public boolean canSuspendToException() {
        return this == Scheduled
                || this == Assigned
                || this == Collected
                || this == AtStation
                || this == Outbound;
    }
}
