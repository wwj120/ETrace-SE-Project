package com.etrace.application;

import com.etrace.domain.CustodyLedger;
import com.etrace.domain.model.Actor;
import com.etrace.domain.model.Role;
import com.etrace.domain.model.TransitionContext;
import com.etrace.domain.model.OrderStatus;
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
    private final Workflow workflow;

    public CertificateApp(PickupOrderRepository orderRepo, OrderItemRepository itemRepo,
                          CategoryRepository categoryRepo, RiskAcknowledgementRepository ackRepo,
                          CertificateRepository certificateRepo, CustodyLedger ledger,
                          Workflow workflow) {
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.categoryRepo = categoryRepo;
        this.ackRepo = ackRepo;
        this.certificateRepo = certificateRepo;
        this.ledger = ledger;
        this.workflow = workflow;
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    @Transactional
    public Certificate issue(Long orderId, Long actorId) {
        PickupOrder order = orderRepo.findForUpdateById(orderId)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "订单不存在"));
        workflow.actor(actorId, order.getResidentId().equals(actorId) ? Role.RESIDENT : Role.ADMIN);
        if (!"ReceivedByRecycler".equals(order.getStatus()) && !"Certified".equals(order.getStatus())) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "当前状态不可导出凭证");
        }

        var existing = certificateRepo.findByOrderId(orderId);
        if (existing.isPresent()) return existing.get();
        List<CustodyEvent> events = ledger.listByOrder(orderId);
        List<OrderItem> items = itemRepo.findByOrderId(orderId);
        RiskAcknowledgement ack = ackRepo.findByOrderId(orderId).orElse(null);

        StringBuilder html = new StringBuilder();
        html.append("<html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width,initial-scale=1'><style>body{max-width:720px;margin:4% auto;padding:0 5%;font:15px/1.65 sans-serif;color:#182d43;overflow-wrap:anywhere}h1{font-size:23px}h3{border-top:1px solid #adb8c4;padding-top:12px}ul{padding-left:20px}</style><title>回收凭证</title></head><body>");
        html.append("<h1>电子废弃物回收凭证</h1>");
        html.append("<p>订单号：").append(order.getOrderNo()).append("</p>");
        html.append("<p>生成时间：").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("</p>");
        html.append("<p>地址：").append(org.springframework.web.util.HtmlUtils.htmlEscape(order.getAddressText())).append("</p>");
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

        Certificate cert = new Certificate();
        cert.setOrderId(orderId);
        if (cert.getCertNo() == null) {
            cert.setCertNo("CERT-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 4));
        }
        cert.setContentHtml(html.toString());
        cert = certificateRepo.save(cert);

        if ("ReceivedByRecycler".equals(order.getStatus())) {
            String from = order.getStatus();
            workflow.transition(order, OrderStatus.Certified, Actor.system(), TransitionContext.empty());
            orderRepo.save(order);
            ledger.append(orderId, "CERTIFIED", from, "Certified", actorId, cert.getCertNo(), "生成凭证");
        }
        return cert;
    }
}