package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.RiskAcknowledgement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RiskAcknowledgementRepository extends JpaRepository<RiskAcknowledgement, Long> {
    Optional<RiskAcknowledgement> findByOrderId(Long orderId);
    boolean existsByOrderId(Long orderId);
}