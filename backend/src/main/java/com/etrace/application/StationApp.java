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
public class StationApp {

    private final PickupOrderRepository orderRepo;
    private final Workflow workflow;
    private final CustodyLedger ledger;

    public StationApp(PickupOrderRepository orderRepo, Workflow workflow, CustodyLedger ledger) {
        this.orderRepo = orderRepo;
        this.workflow = workflow;
        this.ledger = ledger;
    }

    @Transactional
    public PickupOrder checkIn(Long orderId, Long stationId, String note) {
        PickupOrder order = orderRepo.findForUpdateById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        workflow.transition(order, OrderStatus.AtStation, workflow.actor(stationId, Role.STATION), TransitionContext.ofNote(note));
        orderRepo.save(order);
        ledger.append(orderId, "AT_STATION", from, "AtStation", stationId, null, note);
        return order;
    }

    @Transactional
    public PickupOrder outbound(Long orderId, Long stationId, String batchNo, String note) {
        PickupOrder order = orderRepo.findForUpdateById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (batchNo == null || batchNo.isBlank()) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "出站必须填写批次号");
        }
        String from = order.getStatus();
        workflow.transition(order, OrderStatus.Outbound, workflow.actor(stationId, Role.STATION), new TransitionContext(note, null, null, batchNo));
        order.setBatchNo(batchNo);
        orderRepo.save(order);
        ledger.append(orderId, "OUTBOUND", from, "Outbound", stationId, batchNo, note);
        return order;
    }

    @Transactional
    public PickupOrder confirmRecyclerReceive(Long orderId, Long recyclerId, String note) {
        PickupOrder order = orderRepo.findForUpdateById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        workflow.transition(order, OrderStatus.ReceivedByRecycler, workflow.actor(recyclerId, Role.RECYCLER), TransitionContext.ofNote(note));
        orderRepo.save(order);
        ledger.append(orderId, "RECEIVED_BY_RECYCLER", from, "ReceivedByRecycler",
                recyclerId, null, note);
        return order;
    }
}