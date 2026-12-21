package com.kadha.store.repo;

import com.kadha.store.domain.StoreOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<StoreOrder, String> {
    List<StoreOrder> findByUserIdOrderByCreatedAtDesc(String userId);
    List<StoreOrder> findAllByOrderByCreatedAtDesc();
    Optional<StoreOrder> findByNumber(String number);
    Optional<StoreOrder> findByRazorpayOrderId(String razorpayOrderId);

    /** Orders that include the product, placed since the given time, ignoring unpaid and cancelled orders. */
    @Query("select count(distinct o) from StoreOrder o join o.lines l where l.productId = :productId "
            + "and o.createdAt >= :since and o.status not in ('awaiting_payment', 'cancelled')")
    long countOrdersWithProductSince(@Param("productId") String productId, @Param("since") Instant since);
}
