package com.kadha.store.repo;

import com.kadha.store.domain.SiteSetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettingRepository extends JpaRepository<SiteSetting, String> {}
