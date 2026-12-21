package com.kadha.store.repo;

import com.kadha.store.domain.ProductEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;

public interface ProductEventRepository extends JpaRepository<ProductEvent, Long> {
    long countByProductIdAndTypeAndCreatedAtAfter(String productId, String type, Instant since);
}
