package com.etrace.infrastructure;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.*;
import com.etrace.domain.port.OrderRepository;
import com.etrace.infrastructure.entity.Assignment;
import com.etrace.infrastructure.entity.PickupOrder;
import com.etrace.infrastructure.repository.*;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

/** 同一事务中把锁定的 JPA 记录映射为纯 Java 聚合，变更后回写。 */
@Component
public record JpaOrders(PickupOrderRepository orders, AssignmentRepository assignments,
                        OrderItemRepository items, CategoryRepository categories,
                        SysUserRepository users) implements OrderRepository {
    public Optional<Order> findById(String id) {
        return orders.findForUpdateById(Long.valueOf(id)).map(this::toDomain);
    }

    public Order toDomain(PickupOrder row) {
        var lines = items.findByOrderId(row.getId()).stream().map(item -> {
            var c = categories.findById(item.getCategoryId()).orElseThrow();
            return new OrderItem(c.getId().toString(), c.getName(),
                    RiskLevel.valueOf(c.getRiskLevel()), item.getQuantity());
        }).toList();
        var order = new Order(row.getId().toString(), row.getResidentId().toString(),
                row.getZoneId().toString(), row.getSlotDate(), row.getSlotCode(),
                OrderStatus.valueOf(row.getStatus()), lines);
        assignments.findFirstByOrderIdAndActiveTrue(row.getId())
                .ifPresent(a -> order.assignCollector(a.getCollectorId().toString()));
        if (row.getResidentConfirmedAt() != null) {
            order.markResidentConfirmed(row.getResidentConfirmedAt().atZone(ZoneId.systemDefault()).toInstant());
        }
        order.setBatchNo(row.getBatchNo());
        order.setRejectReasonCode(row.getRejectReasonCode());
        return order;
    }

    public Order save(Order order) {
        Long id = Long.valueOf(order.getId());
        PickupOrder row = orders.findById(id).orElseThrow();
        row.setStatus(order.getStatus().name());
        row.setRejectReasonCode(order.getRejectReasonCode());
        row.setBatchNo(order.getBatchNo());
        row.setResidentConfirmedAt(order.getResidentConfirmedAt() == null ? null :
                LocalDateTime.ofInstant(order.getResidentConfirmedAt(), ZoneId.systemDefault()));
        if (order.getStatus() == OrderStatus.Assigned) {
            Long collector = Long.valueOf(order.getCollectorId());
            if (users.findById(collector).filter(u -> "COLLECTOR".equals(u.getRole())).isEmpty()) {
                throw new DomainException(ErrorCode.FORBIDDEN, "目标用户不是有效回收员");
            }
            var old = assignments.findFirstByOrderIdAndActiveTrue(id);
            if (old.isEmpty() || !collector.equals(old.get().getCollectorId())) {
                old.ifPresent(a -> a.setActive(false));
                var a = new Assignment();
                a.setOrderId(id);
                a.setCollectorId(collector);
                assignments.save(a);
            }
        }
        if (order.getStatus() == OrderStatus.Cancelled) {
            assignments.findFirstByOrderIdAndActiveTrue(id).ifPresent(a -> a.setActive(false));
        }
        return order;
    }
}
