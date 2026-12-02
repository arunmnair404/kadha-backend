package com.kadha.store.repo;

import com.kadha.store.domain.AuthToken;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenRepository extends JpaRepository<AuthToken, String> {}
