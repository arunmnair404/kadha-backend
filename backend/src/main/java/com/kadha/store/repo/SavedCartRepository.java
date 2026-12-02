package com.kadha.store.repo;

import com.kadha.store.domain.SavedCart;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;

public interface SavedCartRepository extends JpaRepository<SavedCart, String> {
    List<SavedCart> findByRemindedFalseAndUpdatedAtBefore(Instant cutoff);
}
