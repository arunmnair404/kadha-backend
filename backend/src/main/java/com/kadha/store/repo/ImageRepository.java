package com.kadha.store.repo;

import com.kadha.store.domain.StoredImage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImageRepository extends JpaRepository<StoredImage, String> {}
