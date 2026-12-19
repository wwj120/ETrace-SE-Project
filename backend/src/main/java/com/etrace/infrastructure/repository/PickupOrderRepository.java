package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.PickupOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PickupOrderRepository extends JpaRepository<PickupOrder, Long> {

    long countByZoneIdAndSlotDateAndSlotCodeAndStatusIn(
            Long zoneId, LocalDate slotDate, String slotCode, List<String> statuses);

    List<PickupOrder> findByResidentIdOrderByCreatedAtDesc(Long residentId);

    List<PickupOrder> findAllByOrderByCreatedAtDesc();
}