package com.etrace.domain;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.AckMethod;
import com.etrace.domain.model.Actor;
import com.etrace.domain.model.CustodyEventDraft;
import com.etrace.domain.model.ErrorCode;
import com.etrace.domain.model.EventType;
import com.etrace.domain.model.Order;
import com.etrace.domain.model.OrderItem;
import com.etrace.domain.model.OrderStatus;
import com.etrace.domain.model.RiskAcknowledgement;
import com.etrace.domain.model.RiskLevel;
import com.etrace.domain.model.Role;
import com.etrace.domain.model.TransitionContext;
import com.etrace.domain.port.RiskAcknowledgementRepository;
import com.etrace.domain.service.OrderFSM;
import com.etrace.domain.service.RiskGate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 成员 A 领域层核心单元测试（OrderFSM 16条迁移、RiskGate 门禁、Exception 出口与终态拦截）。
 */
class OrderFSMAndRiskGateTest {

    private Map<String, RiskAcknowledgement> ackStore;
    private OrderFSM fsm;

    @BeforeEach
    void setUp() {
        ackStore = new HashMap<>();
        RiskAcknowledgementRepository ackRepo = new RiskAcknowledgementRepository() {
            @Override
            public Optional<RiskAcknowledgement> findByOrderId(String orderId) {
                return Optional.ofNullable(ackStore.get(orderId));
            }

            @Override
            public RiskAcknowledgement save(RiskAcknowledgement ack) {
                ackStore.put(ack.orderId(), ack);
                return ack;
            }
        };
        fsm = new OrderFSM(new RiskGate(ackRepo));
    }

    private Order newHighRiskOrder(String orderId, OrderStatus status) {
        return new Order(
                orderId,
                "resident1",
                "zone-a",
                LocalDate.of(2026, 12, 18),
                "09:00-12:00",
                status,
                List.of(
                        new OrderItem("cat-phone", "智能手机", RiskLevel.HIGH, 1),
                        new OrderItem("cat-small", "小家电", RiskLevel.LOW, 1)
                )
        );
    }

    @Test
    void illegalTransitionFromScheduledToCollectedShouldFailWithoutMutatingStatus() {
        Order order = newHighRiskOrder("E001", OrderStatus.Scheduled);
        DomainException ex = assertThrows(
                DomainException.class,
                () -> fsm.transition(order, OrderStatus.Collected, new Actor("collector1", Role.COLLECTOR), TransitionContext.empty())
        );
        assertEquals(ErrorCode.ILLEGAL_TRANSITION, ex.getCode());
        assertEquals(OrderStatus.Scheduled, order.getStatus());
    }

    @Test
    void highRiskOrderWithoutAckShouldBeBlockedByRiskGate() {
        Order order = newHighRiskOrder("E002", OrderStatus.Assigned);
        order.assignCollector("collector1");
        order.markResidentConfirmed(Instant.now());

        DomainException ex = assertThrows(
                DomainException.class,
                () -> fsm.transition(order, OrderStatus.Collected, new Actor("collector1", Role.COLLECTOR), TransitionContext.ofNote("现场核验"))
        );
        assertEquals(ErrorCode.RISK_GATE_BLOCKED, ex.getCode());
        assertEquals(OrderStatus.Assigned, order.getStatus());
    }

    @Test
    void highRiskOrderWithAckShouldPassGoldenPathToCertified() {
        Order order = newHighRiskOrder("E003", OrderStatus.Scheduled);

        CustodyEventDraft scheduled = fsm.scheduleInitial(order, new Actor("resident1", Role.RESIDENT), "居民下单");
        assertEquals(EventType.ORDER_SCHEDULED, scheduled.eventType());

        fsm.transition(order, OrderStatus.Assigned, new Actor("admin1", Role.ADMIN), new TransitionContext("派单", "collector1", null, null));
        assertEquals(OrderStatus.Assigned, order.getStatus());

        ackStore.put("E003", new RiskAcknowledgement("E003", "resident1", AckMethod.SELF_WIPE_DECLARED, "v1.0", Instant.now()));
        fsm.transition(order, OrderStatus.Collected, new Actor("collector1", Role.COLLECTOR), TransitionContext.ofNote("已核验"));
        assertEquals(OrderStatus.Collected, order.getStatus());

        fsm.transition(order, OrderStatus.AtStation, new Actor("station1", Role.STATION), TransitionContext.ofNote("入库"));
        fsm.transition(order, OrderStatus.Outbound, new Actor("station1", Role.STATION), new TransitionContext("出站", null, null, "B20261218-01"));
        fsm.transition(order, OrderStatus.ReceivedByRecycler, new Actor("recycler1", Role.RECYCLER), TransitionContext.ofNote("接收"));
        CustodyEventDraft certified = fsm.transition(order, OrderStatus.Certified, Actor.system(), TransitionContext.ofNote("生成凭证"));

        assertEquals(OrderStatus.Certified, order.getStatus());
        assertEquals(EventType.CERTIFIED, certified.eventType());
    }

    @Test
    void exceptionCanOnlyBeResolvedByAdminToAssignedOrCancelled() {
        Order order = newHighRiskOrder("E004", OrderStatus.Assigned);
        order.assignCollector("collector1");

        fsm.transition(order, OrderStatus.Exception, new Actor("admin1", Role.ADMIN), TransitionContext.ofNote("居民临时改期"));
        assertEquals(OrderStatus.Exception, order.getStatus());

        DomainException forbidden = assertThrows(
                DomainException.class,
                () -> fsm.transition(order, OrderStatus.Assigned, new Actor("collector1", Role.COLLECTOR), TransitionContext.empty())
        );
        assertEquals(ErrorCode.FORBIDDEN, forbidden.getCode());

        CustodyEventDraft resolved = fsm.transition(order, OrderStatus.Assigned, new Actor("admin1", Role.ADMIN), new TransitionContext("恢复履约", "collector1", null, null));
        assertEquals(OrderStatus.Assigned, order.getStatus());
        assertEquals(EventType.EXCEPTION_RESOLVED, resolved.eventType());
    }
}
