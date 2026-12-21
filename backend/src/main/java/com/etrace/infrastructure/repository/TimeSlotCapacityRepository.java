package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.TimeSlotCapacity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TimeSlotCapacityRepository extends JpaRepository<TimeSlotCapacity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TimeSlotCapacity> findForUpdateById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TimeSlotCapacity t where t.zoneId = :zoneId and t.slotDate = :slotDate and t.slotCode = :slotCode")
    Optional<TimeSlotCapacity> lockSlot(@Param("zoneId") Long zoneId,
                                        @Param("slotDate") LocalDate slotDate,
                                        @Param("slotCode") String slotCode);

    List<TimeSlotCapacity> findByZoneIdAndSlotDateBetween(Long zoneId, LocalDate start, LocalDate end);
}