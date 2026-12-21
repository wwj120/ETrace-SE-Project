package com.etrace.interfaces.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.etrace.application.*;
import com.etrace.domain.CustodyLedger;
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
    private final JpaCollectApp collectApp;
    private final StationApp stationApp;
    private final CertificateApp certificateApp;
    private final CustodyLedger ledger;
    private final PickupOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final RiskAcknowledgementRepository ackRepo;
    private final SysUserRepository userRepo;

    public OrderController(OrderApp orderApp, DispatchApp dispatchApp, JpaCollectApp collectApp,
                           StationApp stationApp, CertificateApp certificateApp,
                           CustodyLedger ledger, PickupOrderRepository orderRepo,
                           OrderItemRepository itemRepo, RiskAcknowledgementRepository ackRepo,
                           SysUserRepository userRepo) {
        this.orderApp = orderApp;
        this.dispatchApp = dispatchApp;
        this.collectApp = collectApp;
        this.stationApp = stationApp;
        this.certificateApp = certificateApp;
        this.ledger = ledger;
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.ackRepo = ackRepo;
        this.userRepo = userRepo;
    }

    private SysUser currentUser() {
        long id = StpUtil.getLoginIdAsLong();
        return userRepo.findById(id)
                .orElseThrow(() -> new DomainException(ErrorCodes.NOT_FOUND, "用户不存在"));
    }

    @PostMapping
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody OrderApp.CreateOrderCmd cmd,
                                      @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        if (!"RESIDENT".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅居民可下单");
        }
        PickupOrder order = orderApp.createOrder(cmd, user.getId());
        return Map.of("id", order.getId(), "orderNo", order.getOrderNo(), "status", order.getStatus());
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String status,
                                          @RequestParam(required = false, defaultValue = "false") boolean mine,
                                          @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        List<PickupOrder> orders;
        if (mine || "RESIDENT".equals(user.getRole())) {
            orders = orderRepo.findByResidentIdOrderByCreatedAtDesc(user.getId());
        } else {
            orders = orderRepo.findAllByOrderByCreatedAtDesc();
        }
        List<Map<String, Object>> res = new ArrayList<>();
        for (PickupOrder o : orders) {
            if (status != null && !status.equals(o.getStatus())) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("orderNo", o.getOrderNo());
            m.put("status", o.getStatus());
            m.put("slotDate", o.getSlotDate());
            m.put("slotCode", o.getSlotCode());
            m.put("phone", CertificateApp.maskPhone(o.getPhone()));
            res.add(m);
        }
        return res;
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id,
                                      @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = orderApp.findById(id);
        if ("RESIDENT".equals(user.getRole()) && !o.getResidentId().equals(user.getId())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能查看他人订单");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("orderNo", o.getOrderNo());
        m.put("status", o.getStatus());
        m.put("slotDate", o.getSlotDate());
        m.put("slotCode", o.getSlotCode());
        m.put("addressText", o.getAddressText());
        m.put("phone", CertificateApp.maskPhone(o.getPhone()));
        m.put("batchNo", o.getBatchNo());
        m.put("residentConfirmedAt", o.getResidentConfirmedAt());
        m.put("items", itemRepo.findByOrderId(id));
        m.put("riskAck", ackRepo.findByOrderId(id).orElse(null));
        m.put("events", ledger.listByOrder(id));
        return m;
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable Long id,
                                      @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = orderApp.cancelOrder(id, user.getId());
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/assign")
    public Map<String, Object> assign(@PathVariable Long id, @RequestBody Map<String, Object> body,
                                      @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        if (!"ADMIN".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅管理员可派单");
        }
        Long collectorId = Long.valueOf(body.get("collectorId").toString());
        PickupOrder o = dispatchApp.assign(id, collectorId, user.getId());
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/risk-ack")
    public Map<String, Object> riskAck(@PathVariable Long id, @RequestBody Map<String, String> body,
                                       @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        orderApp.acknowledgeRisk(id, user.getId(), body.get("method"), body.get("textVersion"));
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/confirm-handover")
    public Map<String, Object> confirmHandover(@PathVariable Long id,
                                               @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        orderApp.confirmHandover(id, user.getId());
        return Map.of("ok", true);
    }

    @PostMapping("/{id}/collect")
    public Map<String, Object> collect(@PathVariable Long id,
                                       @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = collectApp.collect(id, user.getId());
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/reject")
    public Map<String, Object> reject(@PathVariable Long id, @RequestBody Map<String, String> body,
                                      @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = collectApp.reject(id, user.getId(), body.get("reasonCode"), body.get("note"));
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/station/check-in")
    public Map<String, Object> checkIn(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body,
                                       @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = stationApp.checkIn(id, user.getId(), body == null ? null : body.get("note"));
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/station/outbound")
    public Map<String, Object> outbound(@PathVariable Long id, @RequestBody Map<String, String> body,
                                        @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = stationApp.outbound(id, user.getId(), body.get("batchNo"), body.get("note"));
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/recycler/receive")
    public Map<String, Object> receive(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body,
                                       @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = stationApp.confirmRecyclerReceive(id, user.getId(), body == null ? null : body.get("note"));
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/certificate")
    public Map<String, Object> issueCertificate(@PathVariable Long id,
                                                @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = orderApp.findById(id);
        if ("RESIDENT".equals(user.getRole()) && !o.getResidentId().equals(user.getId())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能操作他人订单");
        }
        Certificate cert = certificateApp.issue(id, user.getId(), user.getRole());
        return Map.of("certNo", cert.getCertNo(), "status", orderApp.findById(id).getStatus());
    }

    @GetMapping("/{id}/certificate")
    public String getCertificate(@PathVariable Long id,
                                 @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        PickupOrder o = orderApp.findById(id);
        if ("RESIDENT".equals(user.getRole()) && !o.getResidentId().equals(user.getId())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "不能查看他人凭证");
        }
        return certificateApp.issue(id, user.getId(), user.getRole()).getContentHtml();
    }

    @PostMapping("/{id}/exception")
    public Map<String, Object> suspend(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body,
                                       @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        if (!"ADMIN".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅 ADMIN 可挂起");
        }
        PickupOrder o = orderApp.suspend(id, user.getId(), body == null ? null : body.get("note"));
        return Map.of("status", o.getStatus());
    }

    @PostMapping("/{id}/exception/resolve")
    public Map<String, Object> resolve(@PathVariable Long id, @RequestBody Map<String, String> body,
                                       @RequestHeader(value = "satoken", required = false) String satoken) {
        SysUser user = currentUser();
        if (!"ADMIN".equals(user.getRole())) {
            throw new DomainException(ErrorCodes.FORBIDDEN, "仅 ADMIN 可处理异常");
        }
        PickupOrder o = orderApp.resolveException(id, user.getId(), body.get("action"), body.get("note"));
        return Map.of("status", o.getStatus());
    }
}
