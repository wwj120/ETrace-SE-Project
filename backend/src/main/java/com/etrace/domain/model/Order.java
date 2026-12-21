package com.etrace.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 回收订单聚合根（纯 Java 领域模型）。
 */
public class Order {
    private final String id;
    private final String residentId;
    private final String zoneId;
    private final LocalDate slotDate;
    private final String slotCode;
    private final List<OrderItem> items;

    private OrderStatus status;
    private String collectorId;
    private Instant residentConfirmedAt;
    private String batchNo;
    private String rejectReasonCode;

    public Order(
            String id,
            String residentId,
            String zoneId,
            LocalDate slotDate,
            String slotCode,
            OrderStatus status,
            List<OrderItem> items
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.residentId = Objects.requireNonNull(residentId, "residentId must not be null");
        this.zoneId = Objects.requireNonNull(zoneId, "zoneId must not be null");
        this.slotDate = Objects.requireNonNull(slotDate, "slotDate must not be null");
        this.slotCode = Objects.requireNonNull(slotCode, "slotCode must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.items = new ArrayList<>(Objects.requireNonNull(items, "items must not be null"));
    }

    public boolean hasHighRiskItem() {
        return items.stream().anyMatch(OrderItem::isHighRisk);
    }

    public boolean isOwnedByResident(String userId) {
        return Objects.equals(this.residentId, userId);
    }

    public boolean isAssignedToCollector(String userId) {
        return Objects.equals(this.collectorId, userId);
    }

    public void assignCollector(String collectorId) {
        this.collectorId = collectorId;
    }

    public void markResidentConfirmed(Instant confirmedAt) {
        this.residentConfirmedAt = Objects.requireNonNull(confirmedAt, "confirmedAt must not be null");
    }

    public void resetHandover() {
        residentConfirmedAt = null;
        batchNo = null;
    }

    public void setStatus(OrderStatus status) {
        this.status = Objects.requireNonNull(status, "status must not be null");
    }

    public void setBatchNo(String batchNo) {
        this.batchNo = batchNo;
    }

    public void setRejectReasonCode(String rejectReasonCode) {
        this.rejectReasonCode = rejectReasonCode;
    }

    public String getId() {
        return id;
    }

    public String getResidentId() {
        return residentId;
    }

    public String getZoneId() {
        return zoneId;
    }

    public LocalDate getSlotDate() {
        return slotDate;
    }

    public String getSlotCode() {
        return slotCode;
    }

    public List<OrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getCollectorId() {
        return collectorId;
    }

    public Instant getResidentConfirmedAt() {
        return residentConfirmedAt;
    }

    public String getBatchNo() {
        return batchNo;
    }

    public String getRejectReasonCode() {
        return rejectReasonCode;
    }
}
