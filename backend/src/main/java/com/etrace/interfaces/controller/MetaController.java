package com.etrace.interfaces.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.etrace.infrastructure.entity.Category;
import com.etrace.infrastructure.entity.ServiceZone;
import com.etrace.infrastructure.repository.CategoryRepository;
import com.etrace.infrastructure.repository.ServiceZoneRepository;
import com.etrace.infrastructure.repository.TimeSlotCapacityRepository;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/meta")
public class MetaController {

    private final ServiceZoneRepository zoneRepo;
    private final CategoryRepository categoryRepo;
    private final TimeSlotCapacityRepository slotRepo;

    public MetaController(ServiceZoneRepository zoneRepo, CategoryRepository categoryRepo,
                          TimeSlotCapacityRepository slotRepo) {
        this.zoneRepo = zoneRepo;
        this.categoryRepo = categoryRepo;
        this.slotRepo = slotRepo;
    }

    @GetMapping("/init")
    public Map<String, Object> init(@RequestHeader(value = "satoken", required = false) String satoken) {
        StpUtil.checkLogin();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("zones", zoneRepo.findByEnabledTrue());
        res.put("categories", categoryRepo.findByEnabledTrue());
        res.put("slots", slotRepo.findAll());
        return res;
    }
}