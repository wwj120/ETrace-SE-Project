package com.etrace.domain.service;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.Actor;
import com.etrace.domain.model.CustodyEventDraft;
import com.etrace.domain.model.ErrorCode;
import com.etrace.domain.model.EventType;
import com.etrace.domain.model.Order;
import com.etrace.domain.model.OrderStatus;
import com.etrace.domain.model.Role;
import com.etrace.domain.model.TransitionContext;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 订单有限状态机（严格对齐 03-概要设计说明书 §4.2 的 16 条合法迁移表）。
 * 任何非终态/终态的非法跳转均抛出 ILLEGAL_TRANSITION 且不修改订单状态（INV-1）。
 */
public class OrderFSM {

    private record TransitionRule(
            OrderStatus from,
            OrderStatus to,
            Set<Role> allowedRoles,
            EventType eventType
    ) {}

    // 15 条已存在订单之间的合法迁移 + 建单初始迁移 (null -> Scheduled) 共 16 条
    private static final List<TransitionRule> RULES = List.of(
            new TransitionRule(OrderStatus.Scheduled, OrderStatus.Assigned, Set.of(Role.ADMIN), EventType.ORDER_ASSIGNED),
            new TransitionRule(OrderStatus.Scheduled, OrderStatus.Cancelled, Set.of(Role.RESIDENT), EventType.CANCELLED),
            new TransitionRule(OrderStatus.Scheduled, OrderStatus.Exception, Set.of(Role.ADMIN), EventType.EXCEPTION),

            new TransitionRule(OrderStatus.Assigned, OrderStatus.Collected, Set.of(Role.COLLECTOR), EventType.COLLECTED),
            new TransitionRule(OrderStatus.Assigned, OrderStatus.Rejected, Set.of(Role.COLLECTOR), EventType.REJECTED),
            new TransitionRule(OrderStatus.Assigned, OrderStatus.Exception, Set.of(Role.ADMIN), EventType.EXCEPTION),

            new TransitionRule(OrderStatus.Collected, OrderStatus.AtStation, Set.of(Role.STATION), EventType.AT_STATION),
            new TransitionRule(OrderStatus.Collected, OrderStatus.Exception, Set.of(Role.ADMIN), EventType.EXCEPTION),

            new TransitionRule(OrderStatus.AtStation, OrderStatus.Outbound, Set.of(Role.STATION), EventType.OUTBOUND),
            new TransitionRule(OrderStatus.AtStation, OrderStatus.Exception, Set.of(Role.ADMIN), EventType.EXCEPTION),

            new TransitionRule(OrderStatus.Outbound, OrderStatus.ReceivedByRecycler, Set.of(Role.RECYCLER), EventType.RECEIVED_BY_RECYCLER),
            new TransitionRule(OrderStatus.Outbound, OrderStatus.Exception, Set.of(Role.ADMIN), EventType.EXCEPTION),

            // 居民或管理员触发 POST /api/orders/{id}/certificate 时，由应用层以 Actor.system() 或 ADMIN 身份生成凭证
            new TransitionRule(OrderStatus.ReceivedByRecycler, OrderStatus.Certified, Set.of(Role.ADMIN, Role.SYSTEM), EventType.CERTIFIED),

            new TransitionRule(OrderStatus.Exception, OrderStatus.Assigned, Set.of(Role.ADMIN), EventType.EXCEPTION_RESOLVED),
            new TransitionRule(OrderStatus.Exception, OrderStatus.Cancelled, Set.of(Role.ADMIN), EventType.CANCELLED)
    );

    private final RiskGate riskGate;

    public OrderFSM(RiskGate riskGate) {
        this.riskGate = Objects.requireNonNull(riskGate, "riskGate must not be null");
    }

    /**
     * 第 1 条合法迁移：建单即 Scheduled（不含 Created）。
     */
    public CustodyEventDraft scheduleInitial(Order order, Actor actor, String note) {
        Objects.requireNonNull(order, "order must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        if (actor.role() != Role.RESIDENT && actor.role() != Role.SYSTEM) {
            throw new DomainException(ErrorCode.FORBIDDEN, "仅居民或系统可执行初始建单", order.getId());
        }
        if (order.getStatus() != OrderStatus.Scheduled) {
            throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "初始订单状态必须为 Scheduled", order.getId());
        }
        return new CustodyEventDraft(
                order.getId(),
                EventType.ORDER_SCHEDULED,
                null,
                OrderStatus.Scheduled,
                actor.userId(),
                actor.role(),
                note,
                Instant.now()
        );
    }

    /**
     * 执行状态迁移（第 2~16 条合法迁移），校验失败时保持 order.status 不变。
     */
    public CustodyEventDraft transition(Order order, OrderStatus toStatus, Actor actor, TransitionContext ctx) {
        Objects.requireNonNull(order, "order must not be null");
        Objects.requireNonNull(toStatus, "toStatus must not be null");
        Objects.requireNonNull(actor, "actor must not be null");
        TransitionContext safeCtx = ctx != null ? ctx : TransitionContext.empty();

        OrderStatus fromStatus = order.getStatus();
        TransitionRule matched = RULES.stream()
                .filter(r -> r.from() == fromStatus && r.to() == toStatus)
                .findFirst()
                .orElseThrow(() -> new DomainException(
                        ErrorCode.ILLEGAL_TRANSITION,
                        "非法状态迁移: " + fromStatus + " -> " + toStatus,
                        order.getId()
                ));

        if (!matched.allowedRoles().contains(actor.role())) {
            throw new DomainException(
                    ErrorCode.FORBIDDEN,
                    "角色 " + actor.role() + " 无权执行迁移: " + fromStatus + " -> " + toStatus,
                    order.getId()
            );
        }

        // 迁移特定领域前置校验（全部通过后才变更状态）
        if (toStatus == OrderStatus.Collected) {
            riskGate.assertRiskAcked(order);
        } else if (toStatus == OrderStatus.Assigned) {
            String targetCollector = hasText(safeCtx.collectorId()) ? safeCtx.collectorId() : order.getCollectorId();
            if (!hasText(targetCollector)) {
                throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "派单或恢复履约必须指定回收员", order.getId());
            }
            if (fromStatus == OrderStatus.Exception) order.resetHandover();
            order.assignCollector(targetCollector);
        } else if (toStatus == OrderStatus.Rejected) {
            if (!hasText(safeCtx.reasonCode())) {
                throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "拒收必须填写原因码 reasonCode", order.getId());
            }
            order.setRejectReasonCode(safeCtx.reasonCode());
        } else if (toStatus == OrderStatus.Outbound) {
            if (!hasText(safeCtx.batchNo())) {
                throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "站点出站必须填写批次号 batchNo", order.getId());
            }
            order.setBatchNo(safeCtx.batchNo());
        } else if (toStatus == OrderStatus.Exception) {
            if (!hasText(safeCtx.note())) {
                throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "挂起异常必须填写备注说明", order.getId());
            }
        }

        order.setStatus(toStatus);

        return new CustodyEventDraft(
                order.getId(),
                matched.eventType(),
                fromStatus,
                toStatus,
                actor.userId(),
                actor.role(),
                safeCtx.note(),
                Instant.now()
        );
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
