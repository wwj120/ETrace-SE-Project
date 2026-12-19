package com.etrace.domain;

import com.etrace.domain.enums.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.PickupOrder;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class OrderFSM {

    private static final Set<String> TERMINAL = Set.of("Cancelled", "Rejected", "Certified");
    private static final Set<String> SUSPENDABLE = Set.of("Scheduled", "Assigned", "Collected", "AtStation", "Outbound");

    private final RiskGate riskGate;

    public OrderFSM(RiskGate riskGate) {
        this.riskGate = riskGate;
    }

    /**
     * 唯一状态迁移入口。返回事件类型；非法迁移抛 ILLEGAL_TRANSITION。
     */
    public String transition(PickupOrder order, OrderStatus to, Long actorId, String actorRole) {
        String from = order.getStatus();

        if ("Exception".equals(from)) {
            if (!"ADMIN".equals(actorRole)) {
                throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "仅 ADMIN 可处理 Exception 订单");
            }
            if (to == OrderStatus.Assigned) {
                order.setStatus("Assigned");
                return "EXCEPTION_RESOLVED";
            }
            if (to == OrderStatus.Cancelled) {
                order.setStatus("Cancelled");
                return "CANCELLED";
            }
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION);
        }

        if (TERMINAL.contains(from)) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "终态不可迁移");
        }

        if (to == OrderStatus.Exception) {
            if (!"ADMIN".equals(actorRole)) {
                throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "仅 ADMIN 可挂起");
            }
            if (!SUSPENDABLE.contains(from)) {
                throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION);
            }
            order.setStatus("Exception");
            return "EXCEPTION";
        }

        switch (from) {
            case "Scheduled":
                if (to == OrderStatus.Assigned && "ADMIN".equals(actorRole)) {
                    order.setStatus("Assigned");
                    return "ORDER_ASSIGNED";
                }
                if (to == OrderStatus.Cancelled && "RESIDENT".equals(actorRole)) {
                    order.setStatus("Cancelled");
                    return "CANCELLED";
                }
                break;
            case "Assigned":
                if (to == OrderStatus.Collected && "COLLECTOR".equals(actorRole)) {
                    // 统一门禁钩子：任何路径到 Collected 必经 RiskGate
                    riskGate.assertRiskAcked(order);
                    order.setStatus("Collected");
                    return "COLLECTED";
                }
                if (to == OrderStatus.Rejected && "COLLECTOR".equals(actorRole)) {
                    order.setStatus("Rejected");
                    return "REJECTED";
                }
                break;
            case "Collected":
                if (to == OrderStatus.AtStation && "STATION".equals(actorRole)) {
                    order.setStatus("AtStation");
                    return "AT_STATION";
                }
                break;
            case "AtStation":
                if (to == OrderStatus.Outbound && "STATION".equals(actorRole)) {
                    order.setStatus("Outbound");
                    return "OUTBOUND";
                }
                break;
            case "Outbound":
                if (to == OrderStatus.ReceivedByRecycler && "RECYCLER".equals(actorRole)) {
                    order.setStatus("ReceivedByRecycler");
                    return "RECEIVED_BY_RECYCLER";
                }
                break;
            case "ReceivedByRecycler":
                if (to == OrderStatus.Certified && ("ADMIN".equals(actorRole) || "SYSTEM".equals(actorRole))) {
                    order.setStatus("Certified");
                    return "CERTIFIED";
                }
                break;
            default:
                break;
        }

        throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION,
                "非法状态迁移: " + from + " -> " + to + " by " + actorRole);
    }
}