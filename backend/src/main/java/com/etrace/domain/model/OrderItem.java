package com.etrace.domain.model;

import java.util.Objects;

/**
 * 订单回收品类明细值对象。
 */
public record OrderItem(String categoryId, String categoryName, RiskLevel riskLevel, int quantity) {
    public OrderItem {
        Objects.requireNonNull(categoryId, "categoryId must not be null");
        Objects.requireNonNull(riskLevel, "riskLevel must not be null");
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
    }

    public boolean isHighRisk() {
        return riskLevel == RiskLevel.HIGH;
    }
}
