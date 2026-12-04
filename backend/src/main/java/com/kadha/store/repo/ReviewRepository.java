package com.kadha.store.repo;

import com.kadha.store.domain.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, String> {
    List<Review> findByUserId(String userId);
    boolean existsByOrderNumberAndProduct_Id(String orderNumber, String productId);
}
