package com.etrace.application;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.AckMethod;
import com.etrace.domain.model.Actor;
import com.etrace.domain.model.CustodyEventDraft;
import com.etrace.domain.model.ErrorCode;
import com.etrace.domain.model.EventType;
import com.etrace.domain.model.Order;
import com.etrace.domain.model.OrderStatus;
import com.etrace.domain.model.RiskAcknowledgement;
import com.etrace.domain.model.Role;
import com.etrace.domain.model.TransitionContext;
import com.etrace.domain.port.CustodyLedger;
import com.etrace.domain.port.OrderRepository;
import com.etrace.domain.port.RiskAcknowledgementRepository;
import com.etrace.domain.port.SlotCapacityPort;
import com.etrace.domain.service.OrderFSM;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

/**
 * 履约、风险门禁与异常处理应用服务（成员 A 核心负责）。
 * 负责事务边界、操作人归属校验、交接前置检查以及监管链只追加写入。
 */
public class CollectApp {

    public enum ResolveAction {
        RESUME,
        CANCEL
    }

    private final OrderRepository orderRepo;
    private final RiskAcknowledgementRepository riskAckRepo;
    private final CustodyLedger custodyLedger;
    private final SlotCapacityPort slotCapacityPort;
    private final OrderFSM orderFSM;

    public CollectApp(
            OrderRepository orderRepo,
            RiskAcknowledgementRepository riskAckRepo,
            CustodyLedger custodyLedger,
            SlotCapacityPort slotCapacityPort,
            OrderFSM orderFSM
    ) {
        this.orderRepo = Objects.requireNonNull(orderRepo, "orderRepo must not be null");
        this.riskAckRepo = Objects.requireNonNull(riskAckRepo, "riskAckRepo must not be null");
        this.custodyLedger = Objects.requireNonNull(custodyLedger, "custodyLedger must not be null");
        this.slotCapacityPort = Objects.requireNonNull(slotCapacityPort, "slotCapacityPort must not be null");
        this.orderFSM = Objects.requireNonNull(orderFSM, "orderFSM must not be null");
    }

    /**
     * UC07：居民完成高风险设备风险知情确认（不改变订单状态，仅写确认记录与非迁移审计事件）。
     */
    @Transactional
    public RiskAcknowledgement acknowledgeRisk(
            String orderId,
            String residentId,
            AckMethod method,
            String textVersion
    ) {
        Order order = loadOrder(orderId);
        if (!order.isOwnedByResident(residentId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "仅订单所属居民可执行风险确认", orderId);
        }
        if (!order.hasHighRiskItem()) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "该订单不含高风险品类，无需风险确认", orderId);
        }
        if (order.getStatus() != OrderStatus.Scheduled && order.getStatus() != OrderStatus.Assigned) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "仅待派单(Scheduled)或已派单(Assigned)订单可执行风险确认", orderId);
        }
        if (method == null || !"v1.0".equals(textVersion)) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "请使用有效确认方式和告知版本 v1.0", orderId);
        }

        var previous = riskAckRepo.findByOrderId(orderId);
        if (previous.isPresent()) return previous.get();
        Instant now = Instant.now();
        RiskAcknowledgement ack = riskAckRepo.save(
                new RiskAcknowledgement(orderId, residentId, method, textVersion, now)
        );
        custodyLedger.append(new CustodyEventDraft(
                orderId,
                EventType.RISK_ACKNOWLEDGED,
                order.getStatus(),
                order.getStatus(),
                residentId,
                Role.RESIDENT,
                "风险确认方式: " + method + ", 版本: " + textVersion,
                now
        ));
        return ack;
    }

    /**
     * UC06a：居民确认现场交接（写入 residentConfirmedAt，状态保持 Assigned 不变）。
     */
    @Transactional
    public Order confirmHandover(String orderId, String residentId) {
        Order order = loadOrder(orderId);
        if (!order.isOwnedByResident(residentId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "仅订单所属居民可确认现场交接", orderId);
        }
        if (order.getStatus() != OrderStatus.Assigned) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "仅已派单(Assigned)订单可确认现场交接", orderId);
        }
        order.markResidentConfirmed(Instant.now());
        return orderRepo.save(order);
    }

    /**
     * UC06：回收员完成揽收（先校验交接确认，再经 OrderFSM 触发 RiskGate）。
     */
    @Transactional
    public Order collect(String orderId, String collectorId, String note) {
        Order order = loadOrder(orderId);
        if (!order.isAssignedToCollector(collectorId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "仅被指派的回收员可执行揽收", orderId);
        }
        if (order.getStatus() != OrderStatus.Assigned) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "仅已派单(Assigned)订单可执行揽收", orderId);
        }
        if (order.getResidentConfirmedAt() == null) {
            throw new DomainException(ErrorCode.NEED_RESIDENT_CONFIRM, "请先请居民完成现场交接确认", orderId);
        }

        CustodyEventDraft draft = orderFSM.transition(
                order,
                OrderStatus.Collected,
                new Actor(collectorId, Role.COLLECTOR),
                TransitionContext.ofNote(note)
        );
        Order saved = orderRepo.save(order);
        custodyLedger.append(draft);
        return saved;
    }

    /**
     * UC06 异常分支：回收员现场拒收（Assigned -> Rejected）。
     */
    @Transactional
    public Order reject(String orderId, String collectorId, String reasonCode, String note) {
        Order order = loadOrder(orderId);
        if (!order.isAssignedToCollector(collectorId)) {
            throw new DomainException(ErrorCode.FORBIDDEN, "仅被指派的回收员可执行拒收", orderId);
        }

        CustodyEventDraft draft = orderFSM.transition(
                order,
                OrderStatus.Rejected,
                new Actor(collectorId, Role.COLLECTOR),
                new TransitionContext(note, null, reasonCode, null)
        );
        Order saved = orderRepo.save(order);
        custodyLedger.append(draft);
        return saved;
    }

    /**
     * UC11：管理员将非终态订单挂起为 Exception（BR-12）。
     */
    @Transactional
    public Order markException(String orderId, String adminId, String note) {
        Order order = loadOrder(orderId);
        CustodyEventDraft draft = orderFSM.transition(
                order,
                OrderStatus.Exception,
                new Actor(adminId, Role.ADMIN),
                TransitionContext.ofNote(note)
        );
        Order saved = orderRepo.save(order);
        custodyLedger.append(draft);
        return saved;
    }

    /**
     * UC11：管理员处理异常订单（恢复为 Assigned 或终止为 Cancelled 并释放占槽）。
     */
    @Transactional
    public Order resolveException(
            String orderId,
            String adminId,
            ResolveAction action,
            String collectorId,
            String note
    ) {
        Objects.requireNonNull(action, "action must not be null");
        Order order = loadOrder(orderId);
        Actor admin = new Actor(adminId, Role.ADMIN);

        if (order.getStatus() != OrderStatus.Exception) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "仅可处理异常订单", orderId);
        }
        if (action == ResolveAction.RESUME) {
            slotCapacityPort.reserveSlot(order.getZoneId(), order.getSlotDate(), order.getSlotCode());
            CustodyEventDraft draft = orderFSM.transition(
                    order,
                    OrderStatus.Assigned,
                    admin,
                    new TransitionContext(note, collectorId, null, null)
            );
            Order saved = orderRepo.save(order);
            custodyLedger.append(draft);
            return saved;
        } else {
            CustodyEventDraft draft = orderFSM.transition(
                    order,
                    OrderStatus.Cancelled,
                    admin,
                    TransitionContext.ofNote(note)
            );
            Order saved = orderRepo.save(order);
            slotCapacityPort.releaseSlot(order.getZoneId(), order.getSlotDate(), order.getSlotCode());
            custodyLedger.append(draft);
            return saved;
        }
    }

    private Order loadOrder(String orderId) {
        return orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "订单不存在: " + orderId, orderId));
    }
}
