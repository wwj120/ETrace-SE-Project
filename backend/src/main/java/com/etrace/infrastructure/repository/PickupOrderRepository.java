package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.PickupOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PickupOrderRepository extends JpaRepository<PickupOrder, Long> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    java.util.Optional<PickupOrder> findForUpdateById(Long id);

    long countByZoneIdAndSlotDateAndSlotCodeAndStatusIn(
            Long zoneId, LocalDate slotDate, String slotCode, List<String> statuses);

    List<PickupOrder> findByResidentIdOrderByCreatedAtDesc(Long residentId);

    List<PickupOrder> findAllByOrderByCreatedAtDesc();
}