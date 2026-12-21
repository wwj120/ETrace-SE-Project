package com.etrace.interfaces.controller;

import com.etrace.application.CertificateApp;
import com.etrace.domain.CustodyLedger;
import com.etrace.infrastructure.entity.*;
import com.etrace.infrastructure.repository.*;
import org.springframework.stereotype.Component;
import java.util.*;

@Component
record OrderViews(AssignmentRepository assignments, SysUserRepository users,
                  ServiceZoneRepository zones, OrderItemRepository items, CategoryRepository categories,
                  RiskAcknowledgementRepository risks, CertificateRepository certificates, CustodyLedger ledger) {
    boolean visible(SysUser user, PickupOrder o, boolean detail) {
        return switch (user.getRole()) {
            case "ADMIN" -> true;
            case "RESIDENT" -> user.getId().equals(o.getResidentId());
            case "COLLECTOR" -> assignments.findFirstByOrderIdAndActiveTrue(o.getId())
                    .filter(a -> user.getId().equals(a.getCollectorId())).isPresent();
            case "STATION" -> !detail && Set.of("Collected", "AtStation", "Outbound").contains(o.getStatus());
            case "RECYCLER" -> !detail && "Outbound".equals(o.getStatus());
            default -> false;
        };
    }

    Map<String, Object> render(PickupOrder o, boolean detail) {
        Long id = o.getId();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id.toString());
        m.put("orderNo", o.getOrderNo());
        m.put("residentId", o.getResidentId().toString());
        m.put("residentName", users.findById(o.getResidentId()).orElseThrow().getDisplayName());
        m.put("zoneId", o.getZoneId().toString());
        m.put("zoneName", zones.findById(o.getZoneId()).orElseThrow().getName());
        m.put("status", o.getStatus());
        m.put("slotDate", o.getSlotDate());
        m.put("slotCode", o.getSlotCode());
        m.put("addressText", o.getAddressText());
        m.put("phone", CertificateApp.maskPhone(o.getPhone()));
        m.put("batchNo", o.getBatchNo());
        m.put("rejectReasonCode", o.getRejectReasonCode());
        m.put("residentConfirmedAt", o.getResidentConfirmedAt());
        m.put("createdAt", o.getCreatedAt());
        m.put("updatedAt", o.getUpdatedAt());
        m.put("items", items.findByOrderId(id).stream().map(i -> {
            var c = categories.findById(i.getCategoryId()).orElseThrow();
            return Map.of("id", i.getId().toString(), "categoryId", c.getId().toString(),
                    "categoryCode", c.getCode(), "categoryName", c.getName(),
                    "riskLevel", c.getRiskLevel(), "quantity", i.getQuantity());
        }).toList());
        m.put("assignment", assignments.findFirstByOrderIdAndActiveTrue(id).map(a ->
                Map.of("collectorId", a.getCollectorId().toString(), "active", a.getActive(),
                        "collectorName", users.findById(a.getCollectorId()).orElseThrow().getDisplayName(),
                        "assignedAt", a.getAssignedAt())).orElse(null));
        m.put("riskAck", risks.findByOrderId(id).map(a -> Map.of("method", a.getMethod(),
                "textVersion", a.getTextVersion(), "acknowledgedBy", a.getAcknowledgedBy().toString(),
                "acknowledgedAt", a.getAcknowledgedAt())).orElse(null));
        m.put("certificate", certificates.findByOrderId(id).map(c -> Map.of("certNo", c.getCertNo(),
                "issuedAt", c.getIssuedAt())).orElse(null));
        if (detail) m.put("events", ledger.listByOrder(id).stream().map(e -> {
            var actor = users.findById(e.getActorId()).orElseThrow();
            return Map.of("id", e.getId().toString(), "eventType", e.getEventType(),
                    "fromStatus", e.getFromStatus(), "toStatus", e.getToStatus(),
                    "actorId", actor.getId().toString(), "actorRole", actor.getRole(),
                    "actorName", actor.getDisplayName(), "note", Objects.toString(e.getNote(), ""),
                    "createdAt", e.getCreatedAt());
        }).toList());
        return m;
    }
}
