package com.etrace.interfaces.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.etrace.domain.SlotPolicy;
import com.etrace.domain.exception.DomainException;
import com.etrace.domain.model.ErrorCode;
import com.etrace.infrastructure.entity.*;
import com.etrace.infrastructure.repository.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api")
public class MetaController {
    private final ServiceZoneRepository zones;
    private final CategoryRepository categories;
    private final TimeSlotCapacityRepository slots;
    private final SlotPolicy policy;
    private final SysUserRepository users;

    public MetaController(ServiceZoneRepository zones, CategoryRepository categories,
                          TimeSlotCapacityRepository slots, SlotPolicy policy, SysUserRepository users) {
        this.zones = zones;
        this.categories = categories;
        this.slots = slots;
        this.policy = policy;
        this.users = users;
    }

    private boolean admin() {
        return users.findById(StpUtil.getLoginIdAsLong()).filter(u -> "ADMIN".equals(u.getRole())).isPresent();
    }

    private void requireAdmin() {
        if (!admin()) throw new DomainException(ErrorCode.FORBIDDEN, "仅管理员可操作");
    }

    private Map<String, Object> slot(TimeSlotCapacity s) {
        long used = policy.occupied(s);
        return Map.of("id", s.getId().toString(), "zoneId", s.getZoneId().toString(),
                "slotDate", s.getSlotDate(), "slotCode", s.getSlotCode(), "startTime", s.getStartTime(),
                "endTime", s.getEndTime(), "capacity", s.getCapacity(), "occupied", used,
                "remaining", Math.max(0, s.getCapacity() - used), "version", s.getVersion());
    }

    private Map<String, Object> category(Category c) {
        return Map.of("id", c.getId().toString(), "name", c.getName(), "code", c.getCode(),
                "riskLevel", c.getRiskLevel(), "enabled", c.getEnabled());
    }

    private Map<String, Object> zone(ServiceZone z) {
        return Map.of("id", z.getId().toString(), "name", z.getName(), "code", z.getCode(), "enabled", z.getEnabled());
    }

    @GetMapping("/meta/init")
    @Transactional(readOnly = true)
    public Map<String, Object> init() {
        boolean all = admin();
        var visible = all ? zones.findAll() : zones.findByEnabledTrue();
        var ids = visible.stream().map(ServiceZone::getId).toList();
        return Map.of("zones", visible.stream().map(this::zone).toList(),
                "categories", (all ? categories.findAll() : categories.findByEnabledTrue()).stream().map(this::category).toList(),
                "slots", slots.findAll().stream().filter(s -> ids.contains(s.getZoneId())).map(this::slot).toList());
    }

    @GetMapping("/users")
    public List<Map<String, String>> collectors() {
        requireAdmin();
        return users.findAll().stream().filter(u -> "COLLECTOR".equals(u.getRole()))
                .map(u -> Map.of("id", u.getId().toString(), "username", u.getUsername(),
                        "displayName", u.getDisplayName())).toList();
    }

    record CategoryEdit(String riskLevel, Boolean enabled) {}
    record SlotEdit(Integer capacity) {}
    record ZoneEdit(Boolean enabled) {}

    @PatchMapping("/admin/categories/{id}")
    @Transactional
    public Map<String, Object> updateCategory(@PathVariable Long id, @RequestBody CategoryEdit edit) {
        requireAdmin();
        Category c = categories.findById(id).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "品类不存在"));
        if (edit.riskLevel() == null || !Set.of("LOW", "HIGH", "FORBIDDEN").contains(edit.riskLevel())
                || edit.enabled() == null) throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "品类参数无效");
        c.setRiskLevel(edit.riskLevel());
        c.setEnabled(edit.enabled());
        return category(c);
    }

    @PatchMapping("/admin/zones/{id}")
    @Transactional
    public Map<String, Object> updateZone(@PathVariable Long id, @RequestBody ZoneEdit edit) {
        requireAdmin();
        if (edit.enabled() == null) throw new DomainException(ErrorCode.ILLEGAL_TRANSITION, "缺少服务区状态");
        var zone = zones.findById(id).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "服务区不存在"));
        zone.setEnabled(edit.enabled());
        return zone(zone);
    }

    @PatchMapping("/admin/slots/{id}")
    @Transactional
    public Map<String, Object> updateSlot(@PathVariable Long id, @RequestBody SlotEdit edit) {
        requireAdmin();
        var s = slots.findForUpdateById(id).orElseThrow(() -> new DomainException(ErrorCode.NOT_FOUND, "时段不存在"));
        if (edit.capacity() == null || edit.capacity() < policy.occupied(s))
            throw new DomainException(ErrorCode.SLOT_FULL, "容量不能小于已占名额");
        s.setCapacity(edit.capacity());
        s.setVersion(s.getVersion() + 1);
        return slot(s);
    }
}
