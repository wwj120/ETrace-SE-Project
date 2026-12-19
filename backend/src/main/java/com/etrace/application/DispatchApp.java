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
public class DispatchApp {

    private final PickupOrderRepository orderRepo;
    private final AssignmentRepository assignmentRepo;
    private final OrderFSM orderFSM;
    private final CustodyLedger ledger;

    public DispatchApp(PickupOrderRepository orderRepo, AssignmentRepository assignmentRepo,
                       OrderFSM orderFSM, CustodyLedger ledger) {
        this.orderRepo = orderRepo;
        this.assignmentRepo = assignmentRepo;
        this.orderFSM = orderFSM;
        this.ledger = ledger;
    }

    @Transactional
    public PickupOrder assign(Long orderId, Long collectorId, Long adminId) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.Assigned, adminId, "ADMIN");
        orderRepo.save(order);

        Assignment a = new Assignment();
        a.setOrderId(orderId);
        a.setCollectorId(collectorId);
        a.setActive(true);
        assignmentRepo.save(a);

        ledger.append(orderId, "ORDER_ASSIGNED", from, "Assigned", adminId, null, "管理员派单");
        return order;
    }
}