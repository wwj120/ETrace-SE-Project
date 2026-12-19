package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.ServiceZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceZoneRepository extends JpaRepository<ServiceZone, Long> {
    List<ServiceZone> findByEnabledTrue();
}