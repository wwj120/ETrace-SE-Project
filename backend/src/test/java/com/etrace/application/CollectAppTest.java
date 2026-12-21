package com.etrace.application;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.AckMethod;
import com.etrace.domain.model.CustodyEventDraft;
import com.etrace.domain.model.ErrorCode;
import com.etrace.domain.model.EventType;
import com.etrace.domain.model.Order;
import com.etrace.domain.model.OrderItem;
import com.etrace.domain.model.OrderStatus;
import com.etrace.domain.model.RiskAcknowledgement;
import com.etrace.domain.model.RiskLevel;
import com.etrace.domain.port.CustodyLedger;
import com.etrace.domain.port.OrderRepository;
import com.etrace.domain.port.RiskAcknowledgementRepository;
import com.etrace.domain.port.SlotCapacityPort;
import com.etrace.domain.service.OrderFSM;
import com.etrace.domain.service.RiskGate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * CollectApp 应用服务单元测试（覆盖交接确认、风险门禁、拒收、异常挂起与释放占槽）。
 */
class CollectAppTest {

    private Map<String, Order> orderStore;
    private Map<String, RiskAcknowledgement> ackStore;
    private List<CustodyEventDraft> ledgerEvents;
    private List<String> releasedSlots;
    private CollectApp collectApp;

    @BeforeEach
    void setUp() {
        orderStore = new HashMap<>();
        ackStore = new HashMap<>();
        ledgerEvents = new ArrayList<>();
        releasedSlots = new ArrayList<>();

        OrderRepository orderRepo = new OrderRepository() {
            @Override
            public Optional<Order> findById(String orderId) {
                return Optional.ofNullable(orderStore.get(orderId));
            }

            @Override
            public Order save(Order order) {
                orderStore.put(order.getId(), order);
                return order;
            }
        };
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
        CustodyLedger ledger = new CustodyLedger() {
            @Override
            public CustodyEventDraft append(CustodyEventDraft draft) {
                ledgerEvents.add(draft);
                return draft;
            }

            @Override
            public List<CustodyEventDraft> listByOrder(String orderId) {
                return ledgerEvents.stream().filter(e -> e.orderId().equals(orderId)).toList();
            }
        };
        SlotCapacityPort slotPort = new SlotCapacityPort() {
            public void reserveSlot(String zoneId, java.time.LocalDate slotDate, String slotCode) {}
            public void releaseSlot(String zoneId, java.time.LocalDate slotDate, String slotCode) {
                releasedSlots.add(zoneId + "|" + slotDate + "|" + slotCode);
            }
        };

        OrderFSM fsm = new OrderFSM(new RiskGate(ackRepo));
        collectApp = new CollectApp(orderRepo, ackRepo, ledger, slotPort, fsm);
    }

    private Order seedAssignedHighRiskOrder(String id) {
        Order order = new Order(
                id,
                "resident1",
                "zone-a",
                LocalDate.of(2026, 12, 18),
                "09:00-12:00",
                OrderStatus.Assigned,
                List.of(new OrderItem("cat-phone", "智能手机", RiskLevel.HIGH, 1))
        );
        order.assignCollector("collector1");
        orderStore.put(id, order);
        return order;
    }

    @Test
    void collectWithoutHandoverConfirmShouldThrowNeedResidentConfirm() {
        seedAssignedHighRiskOrder("E101");
        DomainException ex = assertThrows(
                DomainException.class,
                () -> collectApp.collect("E101", "collector1", "尝试揽收")
        );
        assertEquals(ErrorCode.NEED_RESIDENT_CONFIRM, ex.getCode());
        assertEquals(OrderStatus.Assigned, orderStore.get("E101").getStatus());
        assertEquals(0, ledgerEvents.size());
    }

    @Test
    void collectWithHandoverConfirmButNoRiskAckShouldThrowRiskGateBlocked() {
        seedAssignedHighRiskOrder("E102");
        collectApp.confirmHandover("E102", "resident1");
        assertNotNull(orderStore.get("E102").getResidentConfirmedAt());

        DomainException ex = assertThrows(
                DomainException.class,
                () -> collectApp.collect("E102", "collector1", "未确认风险直接揽收")
        );
        assertEquals(ErrorCode.RISK_GATE_BLOCKED, ex.getCode());
        assertEquals(OrderStatus.Assigned, orderStore.get("E102").getStatus());
        assertEquals(0, ledgerEvents.size());
    }

    @Test
    void acknowledgeRiskThenCollectShouldSucceedAndAppendTwoEvents() {
        seedAssignedHighRiskOrder("E103");
        collectApp.confirmHandover("E103", "resident1");
        collectApp.acknowledgeRisk("E103", "resident1", AckMethod.SELF_WIPE_DECLARED, "v1.0");

        assertEquals(OrderStatus.Assigned, orderStore.get("E103").getStatus());
        assertEquals(1, ledgerEvents.size());
        assertEquals(EventType.RISK_ACKNOWLEDGED, ledgerEvents.get(0).eventType());

        Order collected = collectApp.collect("E103", "collector1", "核验通过");
        assertEquals(OrderStatus.Collected, collected.getStatus());
        assertEquals(2, ledgerEvents.size());
        assertEquals(EventType.COLLECTED, ledgerEvents.get(1).eventType());
    }

    @Test
    void collectOnExceptionOrderShouldThrowIllegalTransitionNotNeedConfirm() {
        seedAssignedHighRiskOrder("E104");
        collectApp.markException("E104", "admin1", "临时改期");

        DomainException ex = assertThrows(
                DomainException.class,
                () -> collectApp.collect("E104", "collector1", "异常态误点揽收")
        );
        assertEquals(ErrorCode.ILLEGAL_TRANSITION, ex.getCode());
    }

    @Test
    void resolveExceptionWithCancelShouldReleaseSlot() {
        seedAssignedHighRiskOrder("E105");
        collectApp.markException("E105", "admin1", "无法联系居民");
        Order cancelled = collectApp.resolveException("E105", "admin1", CollectApp.ResolveAction.CANCEL, null, "协商取消");

        assertEquals(OrderStatus.Cancelled, cancelled.getStatus());
        assertEquals(1, releasedSlots.size());
        assertEquals("zone-a|2026-12-18|09:00-12:00", releasedSlots.get(0));
    }

    @Test
    void otherResidentCannotAcknowledgeOrConfirmHandover() {
        seedAssignedHighRiskOrder("E106");
        DomainException ex1 = assertThrows(
                DomainException.class,
                () -> collectApp.acknowledgeRisk("E106", "resident2", AckMethod.SELF_WIPE_DECLARED, "v1.0")
        );
        assertEquals(ErrorCode.FORBIDDEN, ex1.getCode());

        DomainException ex2 = assertThrows(
                DomainException.class,
                () -> collectApp.confirmHandover("E106", "resident2")
        );
        assertEquals(ErrorCode.FORBIDDEN, ex2.getCode());
    }
}
