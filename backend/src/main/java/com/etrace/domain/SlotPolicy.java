package com.etrace.domain;

import com.etrace.domain.exception.DomainException;
import com.etrace.domain.exception.ErrorCodes;
import com.etrace.infrastructure.entity.ServiceZone;
import com.etrace.infrastructure.entity.TimeSlotCapacity;
import com.etrace.infrastructure.repository.PickupOrderRepository;
import com.etrace.infrastructure.repository.ServiceZoneRepository;
import com.etrace.infrastructure.repository.TimeSlotCapacityRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

@Component
public class SlotPolicy implements com.etrace.domain.port.SlotCapacityPort {

    private final TimeSlotCapacityRepository capacityRepo;
    private final PickupOrderRepository orderRepo;
    private final ServiceZoneRepository zoneRepo;

    public SlotPolicy(TimeSlotCapacityRepository capacityRepo,
                      PickupOrderRepository orderRepo,
                      ServiceZoneRepository zoneRepo) {
        this.capacityRepo = capacityRepo;
        this.orderRepo = orderRepo;
        this.zoneRepo = zoneRepo;
    }

    public void reserve(Long zoneId, LocalDate slotDate, String slotCode) {
        if (zoneId == null) {
            throw new DomainException(ErrorCodes.OUT_OF_ZONE, "必须选择服务区");
        }
        ServiceZone zone = zoneRepo.findById(zoneId)
                .orElseThrow(() -> new DomainException(ErrorCodes.OUT_OF_ZONE, "服务区不存在"));
        if (!Boolean.TRUE.equals(zone.getEnabled())) {
            throw new DomainException(ErrorCodes.OUT_OF_ZONE, "服务区未启用");
        }

        TimeSlotCapacity slot = capacityRepo.lockSlot(zoneId, slotDate, slotCode)
                .orElseThrow(() -> new DomainException(ErrorCodes.SLOT_FULL, "时段不存在"));

        if (occupied(slot) >= slot.getCapacity()) {
            throw new DomainException(ErrorCodes.SLOT_FULL, "时段容量已满");
        }
    }

    public long occupied(TimeSlotCapacity slot) {
        return orderRepo.countByZoneIdAndSlotDateAndSlotCodeAndStatusIn(
                slot.getZoneId(), slot.getSlotDate(), slot.getSlotCode(),
                List.of("Scheduled", "Assigned", "Collected"));
    }

    @Override
    public void reserveSlot(String zoneId, LocalDate date, String code) {
        reserve(Long.valueOf(zoneId), date, code);
    }

    @Override
    public void releaseSlot(String zoneId, LocalDate date, String code) {
        // 占用由状态实时计数，无独立计数器要扣减。
        orderRepo.flush();
    }

    /** 时段半开区间相交判断：a.start < b.end && b.start < a.end */
    public static boolean overlaps(String aStart, String aEnd, String bStart, String bEnd) {
        return aStart.compareTo(bEnd) < 0 && bStart.compareTo(aEnd) < 0;
    }
}