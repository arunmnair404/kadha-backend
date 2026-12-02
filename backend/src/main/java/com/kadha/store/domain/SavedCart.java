package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

// A signed-in customer's bag, kept so we can remind them if they leave it behind.
@Entity
@Table(name = "saved_carts")
public class SavedCart {

    @Id
    @Column(length = 20)
    private String userId;

    // JSON array of { "id": productId, "qty": n }
    @Column(length = 4000)
    private String itemsJson = "[]";

    private Instant updatedAt = Instant.now();

    // true once the reminder email has been queued for this bag
    private boolean reminded;

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getItemsJson() { return itemsJson; }
    public void setItemsJson(String itemsJson) { this.itemsJson = itemsJson; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public boolean isReminded() { return reminded; }
    public void setReminded(boolean reminded) { this.reminded = reminded; }
}
