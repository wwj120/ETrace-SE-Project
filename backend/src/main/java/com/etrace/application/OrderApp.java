package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.OrderFSM;
import com.etrace.domain.SlotPolicy;
import com.etrace.domain.enums.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.*;
import com.etrace.infrastructure.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class OrderApp {

    private final SlotPolicy slotPolicy;
    private final OrderFSM orderFSM;
    private final CustodyLedger ledger;
    private final PickupOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final CategoryRepository categoryRepo;
    private final RiskAcknowledgementRepository ackRepo;

    public OrderApp(SlotPolicy slotPolicy, OrderFSM orderFSM, CustodyLedger ledger,
                    PickupOrderRepository orderRepo, OrderItemRepository itemRepo,
                    CategoryRepository categoryRepo, RiskAcknowledgementRepository ackRepo) {
        this.slotPolicy = slotPolicy;
        this.orderFSM = orderFSM;
        this.ledger = ledger;
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.categoryRepo = categoryRepo;
        this.ackRepo = ackRepo;
    }

    public static class CreateOrderCmd {
        public Long zoneId;
        public LocalDate slotDate;
        public String slotCode;
        public String addressText;
        public String phone;
        public List<ItemCmd> items;

        public static class ItemCmd {
            public Long categoryId;
            public Integer quantity;
        }
    }

    @Transactional
    public PickupOrder createOrder(CreateOrderCmd cmd, Long residentId) {
        if (cmd.items == null || cmd.items.isEmpty()) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "至少选择一个品类");
        }

        for (CreateOrderCmd.ItemCmd item : cmd.items) {
            Category category = categoryRepo.findById(item.categoryId)
                    .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "品类不存在"));
            if ("FORBIDDEN".equals(category.getRiskLevel())) {
                throw new DomainException(ErrorCodes.FORBIDDEN_CATEGORY, "含禁收品类");
            }
        }

        slotPolicy.reserve(cmd.zoneId, cmd.slotDate, cmd.slotCode);

        PickupOrder order = new PickupOrder();
        order.setOrderNo("E" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4));
        order.setResidentId(residentId);
        order.setZoneId(cmd.zoneId);
        order.setSlotDate(cmd.slotDate);
        order.setSlotCode(cmd.slotCode);
        order.setAddressText(cmd.addressText);
        order.setPhone(cmd.phone);
        order.setStatus("Scheduled");
        order = orderRepo.save(order);

        for (CreateOrderCmd.ItemCmd item : cmd.items) {
            OrderItem oi = new OrderItem();
            oi.setOrderId(order.getId());
            oi.setCategoryId(item.categoryId);
            oi.setQuantity(item.quantity);
            itemRepo.save(oi);
        }

        ledger.append(order.getId(), "ORDER_SCHEDULED", "", "Scheduled",
                residentId, null, "居民创建预约");

        return order;
    }

    @Transactional
    public PickupOrder cancelOrder(Long orderId, Long residentId) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (!order.getResidentId().equals(residentId)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能操作他人订单");
        }
        if (!"Scheduled".equals(order.getStatus())) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "仅 Scheduled 可取消");
        }
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.Cancelled, residentId, "RESIDENT");
        orderRepo.save(order);
        ledger.append(orderId, "CANCELLED", from, "Cancelled", residentId, null, "居民取消预约");
        return order;
    }

    @Transactional
    public void acknowledgeRisk(Long orderId, Long residentId, String method, String textVersion) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (!order.getResidentId().equals(residentId)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能操作他人订单");
        }
        if (ackRepo.existsByOrderId(orderId)) {
            return;
        }
        RiskAcknowledgement ack = new RiskAcknowledgement();
        ack.setOrderId(orderId);
        ack.setMethod(method);
        ack.setTextVersion(textVersion == null ? "v1.0" : textVersion);
        ack.setAcknowledgedBy(residentId);
        ackRepo.save(ack);

        // 注意：状态不变
        ledger.append(orderId, "RISK_ACKNOWLEDGED", order.getStatus(), order.getStatus(),
                residentId, null, "居民完成风险确认: " + method);
    }

    @Transactional
    public void confirmHandover(Long orderId, Long residentId) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (!order.getResidentId().equals(residentId)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能操作他人订单");
        }
        order.setResidentConfirmedAt(LocalDateTime.now());
        orderRepo.save(order);
    }

    public PickupOrder findById(Long orderId) {
        return orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
    }
    @Transactional
    public PickupOrder suspend(Long orderId, Long adminId, String note) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.Exception, adminId, "ADMIN");
        orderRepo.save(order);
        ledger.append(orderId, "EXCEPTION", from, "Exception", adminId, null, note);
        return order;
    }

    @Transactional
    public PickupOrder resolveException(Long orderId, Long adminId, String action, String note) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (!"Exception".equals(order.getStatus())) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "订单不在 Exception 状态");
        }
        String from = order.getStatus();
        if ("RESUME".equals(action)) {
            String eventType = orderFSM.transition(order, OrderStatus.Assigned, adminId, "ADMIN");
            orderRepo.save(order);
            ledger.append(orderId, eventType, from, "Assigned", adminId, null, note);
        } else if ("CANCEL".equals(action)) {
            String eventType = orderFSM.transition(order, OrderStatus.Cancelled, adminId, "ADMIN");
            orderRepo.save(order);
            ledger.append(orderId, eventType, from, "Cancelled", adminId, null, note);
        } else {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "未知 action");
        }
        return order;
    }
}