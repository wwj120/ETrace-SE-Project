package com.etrace.domain.model;

/**
 * 全系统 8 个稳定业务错误码及对应 HTTP 状态码。
 */
public enum ErrorCode {
    OUT_OF_ZONE(400),
    SLOT_FULL(409),
    FORBIDDEN_CATEGORY(400),
    ILLEGAL_TRANSITION(409),
    RISK_GATE_BLOCKED(409),
    NEED_RESIDENT_CONFIRM(409),
    FORBIDDEN(403),
    NOT_FOUND(404);

    private final int httpStatus;

    ErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
