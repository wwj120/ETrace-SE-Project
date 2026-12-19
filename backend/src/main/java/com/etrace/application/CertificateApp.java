package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.OrderFSM;
import com.etrace.domain.enums.OrderStatus;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.*;
import com.etrace.infrastructure.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
public class CertificateApp {

    private final PickupOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final CategoryRepository categoryRepo;
    private final RiskAcknowledgementRepository ackRepo;
    private final CertificateRepository certificateRepo;
    private final CustodyLedger ledger;
    private final OrderFSM orderFSM;

    public CertificateApp(PickupOrderRepository orderRepo, OrderItemRepository itemRepo,
                          CategoryRepository categoryRepo, RiskAcknowledgementRepository ackRepo,
                          CertificateRepository certificateRepo, CustodyLedger ledger,
                          OrderFSM orderFSM) {
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.categoryRepo = categoryRepo;
        this.ackRepo = ackRepo;
        this.certificateRepo = certificateRepo;
        this.ledger = ledger;
        this.orderFSM = orderFSM;
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    @Transactional
    public Certificate issue(Long orderId, Long actorId, String actorRole) {
        PickupOrder order = orderRepo.findById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        if (!"ReceivedByRecycler".equals(order.getStatus()) && !"Certified".equals(order.getStatus())) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "当前状态不可导出凭证");
        }

        List<CustodyEvent> events = ledger.listByOrder(orderId);
        List<OrderItem> items = itemRepo.findByOrderId(orderId);
        RiskAcknowledgement ack = ackRepo.findByOrderId(orderId).orElse(null);

        StringBuilder html = new StringBuilder();
        html.append("<html><head><meta charset='UTF-8'><title>回收凭证</title></head><body>");
        html.append("<h1>电子废弃物回收凭证</h1>");
        html.append("<p>订单号：").append(order.getOrderNo()).append("</p>");
        html.append("<p>生成时间：").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("</p>");
        html.append("<p>手机号：").append(maskPhone(order.getPhone())).append("</p>");
        html.append("<h3>品类明细</h3><ul>");
        for (OrderItem it : items) {
            Category c = categoryRepo.findById(it.getCategoryId()).orElse(null);
            html.append("<li>").append(c == null ? "未知品类" : c.getName())
                    .append(" x ").append(it.getQuantity()).append("</li>");
        }
        html.append("</ul>");
        html.append("<h3>监管链关键节点</h3><ul>");
        for (CustodyEvent e : events) {
            html.append("<li>").append(e.getEventType()).append(" @ ")
                    .append(e.getCreatedAt()).append("</li>");
        }
        html.append("</ul>");
        if (ack != null) {
            html.append("<h3>风险确认摘要</h3>");
            html.append("<p>方式：").append(ack.getMethod())
                    .append("，版本：").append(ack.getTextVersion())
                    .append("，时间：").append(ack.getAcknowledgedAt()).append("</p>");
        }
        html.append("<hr><p><strong>本凭证为教学演示凭证，不构成法定环保文书。</strong></p>");
        html.append("</body></html>");

        Certificate cert = certificateRepo.findByOrderId(orderId).orElseGet(Certificate::new);
        cert.setOrderId(orderId);
        if (cert.getCertNo() == null) {
            cert.setCertNo("CERT-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4));
        }
        cert.setContentHtml(html.toString());
        cert = certificateRepo.save(cert);

        if ("ReceivedByRecycler".equals(order.getStatus())) {
            String from = order.getStatus();
            orderFSM.transition(order, OrderStatus.Certified, actorId, "SYSTEM");
            orderRepo.save(order);
            ledger.append(orderId, "CERTIFIED", from, "Certified", actorId, cert.getCertNo(), "生成凭证");
        }
        return cert;
    }
}