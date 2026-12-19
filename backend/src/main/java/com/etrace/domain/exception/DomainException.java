package com.etrace.domain.exception;

import com.etrace.domain.model.ErrorCode;

/**
 * 领域与业务规则异常，统一携带稳定错误码与订单号。
 */
public class DomainException extends RuntimeException {
    private final ErrorCode code;
    private final String orderId;

    public DomainException(String code) {
        this(code, code);
    }

    public DomainException(String code, String message) {
        this(ErrorCode.valueOf(code), message);
    }

    public DomainException(ErrorCode code, String message) {
        this(code, message, null);
    }

    public DomainException(ErrorCode code, String message, String orderId) {
        super(message);
        this.code = code;
        this.orderId = orderId;
    }

    public ErrorCode getCode() {
        return code;
    }

    public String getOrderId() {
        return orderId;
    }
}
