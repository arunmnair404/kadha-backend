package com.kadha.store.repo;

import com.kadha.store.domain.EmailMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EmailRepository extends JpaRepository<EmailMessage, String> {
    List<EmailMessage> findByStatusOrderByCreatedAtAsc(String status);
    List<EmailMessage> findTop100ByOrderByCreatedAtDesc();
}
