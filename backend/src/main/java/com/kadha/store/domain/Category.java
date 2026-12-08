package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A fabric category the admin can assign to a piece, such as "semi silk". Created from the admin dashboard. */
@Entity
@Table(name = "categories")
public class Category {

    @Id
    @Column(length = 20)
    private String id;

    @Column(length = 60, nullable = false, unique = true)
    private String name;

    private Instant createdAt = Instant.now();

    public Category() {}
    public Category(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
