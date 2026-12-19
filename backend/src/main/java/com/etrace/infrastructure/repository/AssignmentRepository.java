package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    Optional<Assignment> findFirstByOrderIdAndActiveTrue(Long orderId);
    List<Assignment> findByCollectorIdAndActiveTrue(Long collectorId);
}