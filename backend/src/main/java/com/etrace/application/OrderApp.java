package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.model.Role;
import com.etrace.domain.model.TransitionContext;
import com.etrace.domain.SlotPolicy;
import com.etrace.domain.model.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.*;
import com.etrace.infrastructure.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class OrderApp {

    private final SlotPolicy slotPolicy;
    private final Workflow workflow;
    private final CustodyLedger ledger;
    private final PickupOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final CategoryRepository categoryRepo;
    private final CollectApp collect;

    public OrderApp(SlotPolicy slotPolicy, Workflow workflow, CustodyLedger ledger,
                    PickupOrderRepository orderRepo, OrderItemRepository itemRepo,
                    CategoryRepository categoryRepo, CollectApp collect) {
        this.slotPolicy = slotPolicy;
        this.workflow = workflow;
        this.ledger = ledger;
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.categoryRepo = categoryRepo;
        this.collect = collect;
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
        workflow.actor(residentId, Role.RESIDENT);
        if (cmd.addressText == null || cmd.addressText.isBlank() || cmd.addressText.length() > 255
                || cmd.phone == null || !cmd.phone.matches("1[0-9]{10}") || cmd.slotDate == null
                || cmd.slotCode == null || cmd.slotCode.isBlank()) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "地址、电话或时段无效");
        }
        if (cmd.items == null || cmd.items.isEmpty()) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "至少选择一个品类");
        }

        for (CreateOrderCmd.ItemCmd item : cmd.items) {
            if (item == null || item.categoryId == null || item.quantity == null || item.quantity < 1) {
                throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "请填写有效品类与数量");
            }
            Category category = categoryRepo.findById(item.categoryId)
                    .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "品类不存在"));
            if (!category.getEnabled() || "FORBIDDEN".equals(category.getRiskLevel())) {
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
        PickupOrder order = orderRepo.findForUpdateById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (!order.getResidentId().equals(residentId)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能操作他人订单");
        }
        if (!"Scheduled".equals(order.getStatus())) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "仅 Scheduled 可取消");
        }
        String from = order.getStatus();
        workflow.transition(order, OrderStatus.Cancelled, workflow.actor(residentId, Role.RESIDENT), TransitionContext.empty());
        orderRepo.save(order);
        ledger.append(orderId, "CANCELLED", from, "Cancelled", residentId, null, "居民取消预约");
        return order;
    }

    @Transactional
    public void acknowledgeRisk(Long orderId, Long residentId, String method, String textVersion) {
        com.etrace.domain.model.AckMethod choice;
        try {
            choice = com.etrace.domain.model.AckMethod.valueOf(method == null ? "" : method);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "无效的风险确认方式");
        }
        collect.acknowledgeRisk(orderId.toString(), residentId.toString(), choice, textVersion);
    }

    public void confirmHandover(Long orderId, Long residentId) {
        collect.confirmHandover(orderId.toString(), residentId.toString());
    }

    public PickupOrder findById(Long orderId) {
        return orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
    }

    @Transactional
    public PickupOrder suspend(Long orderId, Long adminId, String note) {
        workflow.actor(adminId, Role.ADMIN);
        collect.markException(orderId.toString(), adminId.toString(), note);
        return findById(orderId);
    }

    @Transactional
    public PickupOrder resolveException(Long orderId, Long adminId, String action, String note, Long collectorId) {
        workflow.actor(adminId, Role.ADMIN);
        CollectApp.ResolveAction choice;
        try {
            choice = CollectApp.ResolveAction.valueOf(action == null ? "" : action);
        } catch (IllegalArgumentException e) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "未知处理方式");
        }
        collect.resolveException(orderId.toString(), adminId.toString(), choice,
                collectorId == null ? null : collectorId.toString(), note);
        return findById(orderId);
    }
}
