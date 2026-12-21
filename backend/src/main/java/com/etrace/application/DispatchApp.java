package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.model.Role;
import com.etrace.domain.model.TransitionContext;
import com.etrace.domain.model.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.PickupOrder;
import com.etrace.infrastructure.repository.PickupOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DispatchApp {

    private final PickupOrderRepository orderRepo;
    private final Workflow workflow;
    private final CustodyLedger ledger;

    public DispatchApp(PickupOrderRepository orderRepo,
                       Workflow workflow, CustodyLedger ledger) {
        this.orderRepo = orderRepo;
        this.workflow = workflow;
        this.ledger = ledger;
    }

    @Transactional
    public PickupOrder assign(Long orderId, Long collectorId, Long adminId) {
        PickupOrder order = orderRepo.findForUpdateById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        workflow.transition(order, OrderStatus.Assigned, workflow.actor(adminId, Role.ADMIN),
                new TransitionContext(null, collectorId == null ? null : collectorId.toString(), null, null));

        ledger.append(orderId, "ORDER_ASSIGNED", from, "Assigned", adminId, null, "管理员派单");
        return order;
    }
}