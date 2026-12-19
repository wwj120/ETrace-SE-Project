package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.Certificate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CertificateRepository extends JpaRepository<Certificate, Long> {
    Optional<Certificate> findByOrderId(Long orderId);
}