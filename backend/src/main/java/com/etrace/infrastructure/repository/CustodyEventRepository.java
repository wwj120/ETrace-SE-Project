package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.CustodyEvent;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface CustodyEventRepository extends Repository<CustodyEvent, Long> {
    CustodyEvent save(CustodyEvent event);
    List<CustodyEvent> findByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);
}