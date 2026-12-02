package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A staff account for the admin panel. Each person signs in with their own username and password. */
@Entity
@Table(name = "admin_users")
public class AdminUser {

    @Id
    @Column(length = 20)
    private String id;

    @Column(length = 40, nullable = false, unique = true)
    private String username;

    @Column(length = 80, nullable = false)
    private String displayName;

    // "owner" can manage staff; "editor" can manage the shop but not staff.
    @Column(length = 20, nullable = false)
    private String role;

    @Column(length = 64, nullable = false)
    private String salt;

    @Column(length = 256, nullable = false)
    private String hash;

    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getSalt() { return salt; }
    public void setSalt(String salt) { this.salt = salt; }
    public String getHash() { return hash; }
    public void setHash(String hash) { this.hash = hash; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
