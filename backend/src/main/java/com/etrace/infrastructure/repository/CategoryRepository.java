package com.etrace.infrastructure.repository;

import com.etrace.infrastructure.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    List<Category> findByEnabledTrue();
}