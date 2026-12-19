package com.etrace.domain;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.Category;
import com.etrace.infrastructure.entity.OrderItem;
import com.etrace.infrastructure.entity.PickupOrder;
import com.etrace.infrastructure.repository.CategoryRepository;
import com.etrace.infrastructure.repository.OrderItemRepository;
import com.etrace.infrastructure.repository.RiskAcknowledgementRepository;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class RiskGate {

    private final OrderItemRepository itemRepo;
    private final CategoryRepository categoryRepo;
    private final RiskAcknowledgementRepository ackRepo;

    public RiskGate(OrderItemRepository itemRepo,
                    CategoryRepository categoryRepo,
                    RiskAcknowledgementRepository ackRepo) {
        this.itemRepo = itemRepo;
        this.categoryRepo = categoryRepo;
        this.ackRepo = ackRepo;
    }

    /**
     * 仅检查：若订单含 HIGH 明细，必须存在 RiskAcknowledgement，否则抛 RISK_GATE_BLOCKED
     */
    public void assertRiskAcked(PickupOrder order) {
        List<OrderItem> items = itemRepo.findByOrderId(order.getId());
        boolean hasHigh = items.stream().anyMatch(i -> {
            Category c = categoryRepo.findById(i.getCategoryId()).orElse(null);
            return c != null && "HIGH".equals(c.getRiskLevel());
        });
        if (hasHigh && !ackRepo.existsByOrderId(order.getId())) {
            throw new DomainException(ErrorCodes.RISK_GATE_BLOCKED,
                    "订单包含高风险含数据设备，居民完成风险知情确认前禁止揽收");
        }
    }
}