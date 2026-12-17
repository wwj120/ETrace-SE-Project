package com.etrace.domain.port;

import com.etrace.domain.model.Order;

import java.util.Optional;

/**
 * 订单聚合根仓储端口。
 */
public interface OrderRepository {

    Optional<Order> findById(String orderId);

    Order save(Order order);
}
