package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.OrderFSM;
import com.etrace.domain.enums.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.PickupOrder;
import com.etrace.infrastructure.repository.PickupOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StationApp {

    private final PickupOrderRepository orderRepo;
    private final OrderFSM orderFSM;
    private final CustodyLedger ledger;

    public StationApp(PickupOrderRepository orderRepo, OrderFSM orderFSM, CustodyLedger ledger) {
        this.orderRepo = orderRepo;
        this.orderFSM = orderFSM;
        this.ledger = ledger;
    }

    @Transactional
    public PickupOrder checkIn(Long orderId, Long stationId, String note) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.AtStation, stationId, "STATION");
        orderRepo.save(order);
        ledger.append(orderId, "AT_STATION", from, "AtStation", stationId, null, note);
        return order;
    }

    @Transactional
    public PickupOrder outbound(Long orderId, Long stationId, String batchNo, String note) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (batchNo == null || batchNo.isBlank()) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "出站必须填写批次号");
        }
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.Outbound, stationId, "STATION");
        order.setBatchNo(batchNo);
        orderRepo.save(order);
        ledger.append(orderId, "OUTBOUND", from, "Outbound", stationId, batchNo, note);
        return order;
    }

    @Transactional
    public PickupOrder confirmRecyclerReceive(Long orderId, Long recyclerId, String note) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        String from = order.getStatus();
        orderFSM.transition(order, OrderStatus.ReceivedByRecycler, recyclerId, "RECYCLER");
        orderRepo.save(order);
        ledger.append(orderId, "RECEIVED_BY_RECYCLER", from, "ReceivedByRecycler",
                recyclerId, null, note);
        return order;
    }
}