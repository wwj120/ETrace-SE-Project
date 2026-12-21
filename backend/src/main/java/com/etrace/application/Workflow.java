package com.etrace.application;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.*;
import com.etrace.domain.service.OrderFSM;
import com.etrace.infrastructure.JpaOrders;
import com.etrace.infrastructure.entity.PickupOrder;
import org.springframework.stereotype.Component;

/** 派单、站点和签发服务共用领域迁移表。 */
@Component
public record Workflow(JpaOrders orders, OrderFSM fsm) {
    public Actor actor(Long id, Role required) {
        var user = orders.users().findById(id)
                .filter(u -> required.name().equals(u.getRole()))
                .orElseThrow(() -> new DomainException(ErrorCode.FORBIDDEN, "当前用户无此操作权限"));
        return new Actor(id.toString(), Role.valueOf(user.getRole()));
    }

    public void transition(PickupOrder row, OrderStatus to, Actor actor, TransitionContext ctx) {
        Order order = orders.toDomain(row);
        fsm.transition(order, to, actor, ctx);
        orders.save(order);
    }
}
