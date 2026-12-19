package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.CustodyEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustodyEventRepository extends JpaRepository<CustodyEvent, Long> {
    List<CustodyEvent> findByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);
}