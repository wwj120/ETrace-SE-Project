package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.OrderFSM;
import com.etrace.domain.enums.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.Assignment;
import com.etrace.infrastructure.entity.PickupOrder;
import com.etrace.infrastructure.repository.AssignmentRepository;
import com.etrace.infrastructure.repository.PickupOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JpaCollectApp {

    private final PickupOrderRepository orderRepo;
    private final AssignmentRepository assignmentRepo;
    private final OrderFSM orderFSM;
    private final CustodyLedger ledger;

    public JpaCollectApp(PickupOrderRepository orderRepo, AssignmentRepository assignmentRepo,
                         OrderFSM orderFSM, CustodyLedger ledger) {
        this.orderRepo = orderRepo;
        this.assignmentRepo = assignmentRepo;
        this.orderFSM = orderFSM;
        this.ledger = ledger;
    }

    @Transactional
    public PickupOrder collect(Long orderId, Long collectorId) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));

        Assignment assignment = assignmentRepo.findFirstByOrderIdAndActiveTrue(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.FORBIDDEN, "无派单记录"));
        if (!assignment.getCollectorId().equals(collectorId)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "非指派回收员");
        }

        if (!"Assigned".equals(order.getStatus())) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "非 Assigned 状态不可揽收");
        }
        if (order.getResidentConfirmedAt() == null) {
            throw new DomainException(ErrorCodes.NEED_RESIDENT_CONFIRM, "缺少居民交接确认");
        }

        String from = order.getStatus();
        // OrderFSM 内部会调用 RiskGate.assertRiskAcked
        orderFSM.transition(order, OrderStatus.Collected, collectorId, "COLLECTOR");
        orderRepo.save(order);

        ledger.append(orderId, "COLLECTED", from, "Collected", collectorId, null, "回收员揽收完成");
        return order;
    }

    @Transactional
    public PickupOrder reject(Long orderId, Long collectorId, String reasonCode, String note) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        Assignment assignment = assignmentRepo.findFirstByOrderIdAndActiveTrue(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.FORBIDDEN, "无派单记录"));
        if (!assignment.getCollectorId().equals(collectorId)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "非指派回收员");
        }
        if (reasonCode == null || reasonCode.isBlank()) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "拒收必须填写原因码");
        }
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.Rejected, collectorId, "COLLECTOR");
        order.setRejectReasonCode(reasonCode);
        orderRepo.save(order);
        ledger.append(orderId, "REJECTED", from, "Rejected", collectorId, null,
                note == null ? "拒收: " + reasonCode : note);
        return order;
    }
}
