package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A product page view ("view") or a wishlist add ("wish"). Used for the most-loved ranking. */
@Entity
@Table(name = "product_events", indexes = @Index(name = "idx_product_events", columnList = "productId,type,createdAt"))
public class ProductEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 40, nullable = false)
    private String productId;

    @Column(length = 10, nullable = false)
    private String type;

    @Column(nullable = false)
    private Instant createdAt;

    protected ProductEvent() {}

    public ProductEvent(String productId, String type, Instant createdAt) {
        this.productId = productId;
        this.type = type;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getProductId() { return productId; }
    public String getType() { return type; }
    public Instant getCreatedAt() { return createdAt; }
}
