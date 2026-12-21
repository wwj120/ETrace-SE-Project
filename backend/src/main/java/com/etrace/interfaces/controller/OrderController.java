package com.etrace.interfaces.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.etrace.application.*;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.*;
import com.etrace.infrastructure.repository.*;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderApp orderApp;
    private final DispatchApp dispatchApp;
    private final CollectApp collectApp;
    private final StationApp stationApp;
    private final CertificateApp certificateApp;
    private final OrderViews views;
    private final PickupOrderRepository orderRepo;
    private final SysUserRepository userRepo;

    public OrderController(OrderApp orderApp, DispatchApp dispatchApp, CollectApp collectApp,
                           StationApp stationApp, CertificateApp certificateApp, OrderViews views,
                           PickupOrderRepository orderRepo, SysUserRepository userRepo) {
        this.orderApp = orderApp;
        this.dispatchApp = dispatchApp;
        this.collectApp = collectApp;
        this.stationApp = stationApp;
        this.certificateApp = certificateApp;
        this.views = views;
        this.orderRepo = orderRepo;
        this.userRepo = userRepo;
    }

    private SysUser currentUser() {
        long id = StpUtil.getLoginIdAsLong();
        return userRepo.findById(id)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "用户不存在"));
    }

    @PostMapping
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody OrderApp.CreateOrderCmd cmd) {
        SysUser user = currentUser();
        if (!"RESIDENT".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅居民可下单");
        }
        PickupOrder order = orderApp.createOrder(cmd, user.getId());
        return views.render(order, false);
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) List<String> status,
                                          @RequestParam(defaultValue = "false") boolean mine) {
        SysUser user = currentUser();
        var orders = mine || "RESIDENT".equals(user.getRole())
                ? orderRepo.findByResidentIdOrderByCreatedAtDesc(user.getId())
                : orderRepo.findAllByOrderByCreatedAtDesc();
        return orders.stream().filter(o -> status == null || status.contains(o.getStatus()))
                .filter(o -> views.visible(user, o, false)).map(o -> views.render(o, false)).toList();
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        PickupOrder o = orderApp.findById(id);
        if (!views.visible(currentUser(), o, true)) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "无权查看该订单");
        }
        return views.render(o, true);
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable Long id) {
        SysUser user = currentUser();
        PickupOrder o = orderApp.cancelOrder(id, user.getId());
        return views.render(o, false);
    }

    @PostMapping("/{id}/assign")
    public Map<String, Object> assign(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysUser user = currentUser();
        if (!"ADMIN".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅管理员可派单");
        }
        Long collectorId = collectorId(body.get("collectorId"));
        PickupOrder o = dispatchApp.assign(id, collectorId, user.getId());
        return views.render(o, false);
    }

    @PostMapping("/{id}/risk-ack")
    public Map<String, Object> riskAck(@PathVariable Long id, @RequestBody Map<String, String> body) {
        SysUser user = currentUser();
        orderApp.acknowledgeRisk(id, user.getId(), body.get("method"), body.get("textVersion"));
        return views.render(orderApp.findById(id), false);
    }

    @PostMapping("/{id}/confirm-handover")
    public Map<String, Object> confirmHandover(@PathVariable Long id) {
        SysUser user = currentUser();
        orderApp.confirmHandover(id, user.getId());
        return views.render(orderApp.findById(id), false);
    }

    @PostMapping("/{id}/collect")
    public Map<String, Object> collect(@PathVariable Long id) {
        SysUser user = currentUser();
        collectApp.collect(id.toString(), user.getId().toString(), "回收员揽收完成");
        PickupOrder o = orderApp.findById(id);
        return views.render(o, false);
    }

    @PostMapping("/{id}/reject")
    public Map<String, Object> reject(@PathVariable Long id, @RequestBody Map<String, String> body) {
        SysUser user = currentUser();
        collectApp.reject(id.toString(), user.getId().toString(), body.get("reasonCode"), body.get("note"));
        PickupOrder o = orderApp.findById(id);
        return views.render(o, false);
    }

    @PostMapping("/{id}/station/check-in")
    public Map<String, Object> checkIn(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        SysUser user = currentUser();
        PickupOrder o = stationApp.checkIn(id, user.getId(), body == null ? null : body.get("note"));
        return views.render(o, false);
    }

    @PostMapping("/{id}/station/outbound")
    public Map<String, Object> outbound(@PathVariable Long id, @RequestBody Map<String, String> body) {
        SysUser user = currentUser();
        PickupOrder o = stationApp.outbound(id, user.getId(), body.get("batchNo"), body.get("note"));
        return views.render(o, false);
    }

    @PostMapping("/{id}/recycler/receive")
    public Map<String, Object> receive(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        SysUser user = currentUser();
        PickupOrder o = stationApp.confirmRecyclerReceive(id, user.getId(), body == null ? null : body.get("note"));
        return views.render(o, false);
    }

    private PickupOrder certificateOrder(Long id, SysUser user) {
        PickupOrder o = orderApp.findById(id);
        if (!"ADMIN".equals(user.getRole()) && !user.getId().equals(o.getResidentId())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "无权操作该凭证");
        }
        return o;
    }

    private Map<String, Object> document(PickupOrder o, Certificate c) {
        return Map.of("certNo", c.getCertNo(), "issuedAt", c.getIssuedAt(), "status", "Certified",
                "orderId", o.getId().toString(), "orderNo", o.getOrderNo(), "html", c.getContentHtml());
    }

    @PostMapping("/{id}/certificate")
    public Map<String, Object> issueCertificate(@PathVariable Long id) {
        SysUser user = currentUser();
        return document(certificateOrder(id, user), certificateApp.issue(id, user.getId()));
    }

    @GetMapping("/{id}/certificate")
    public Object getCertificate(@PathVariable Long id, @RequestHeader(value="Accept", defaultValue="") String accept) {
        PickupOrder o = certificateOrder(id, currentUser());
        var c = views.certificates().findByOrderId(id)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "尚未签发凭证"));
        if (accept.contains("application/json")) return document(o, c);
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("text/html;charset=UTF-8"))
                .body(c.getContentHtml());
    }

    private Long collectorId(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException e) {
            throw new DomainException(ErrorCodes.ILLEGAL_TRANSITION, "回收员编号无效");
        }
    }

    @PostMapping("/{id}/exception")
    public Map<String, Object> suspend(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        SysUser user = currentUser();
        if (!"ADMIN".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅 ADMIN 可挂起");
        }
        PickupOrder o = orderApp.suspend(id, user.getId(), body == null ? null : body.get("note"));
        return views.render(o, false);
    }

    @PostMapping("/{id}/exception/resolve")
    public Map<String, Object> resolve(@PathVariable Long id, @RequestBody Map<String, String> body) {
        SysUser user = currentUser();
        if (!"ADMIN".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅 ADMIN 可处理异常");
        }
        PickupOrder o = orderApp.resolveException(id, user.getId(), body.get("action"), body.get("note"), collectorId(body.get("collectorId")));
        return views.render(o, false);
    }
}
