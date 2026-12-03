package com.kadha.store.repo;

import com.kadha.store.domain.StoreOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<StoreOrder, String> {
    List<StoreOrder> findByUserIdOrderByCreatedAtDesc(String userId);
    List<StoreOrder> findAllByOrderByCreatedAtDesc();
    Optional<StoreOrder> findByNumber(String number);
    Optional<StoreOrder> findByRazorpayOrderId(String razorpayOrderId);
}
