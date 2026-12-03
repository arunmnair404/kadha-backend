package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @Column(length = 20)
    private String id;

    @Column(length = 80, nullable = false)
    private String name;

    @Column(length = 160, nullable = false, unique = true)
    private String email;

    @Column(length = 64, nullable = false)
    private String salt;

    @Column(length = 256, nullable = false)
    private String hash;

    // Saved addresses, stored as a JSON array.
    @Column(length = 4000)
    private String addressesJson = "[]";

    private Instant createdAt = Instant.now();

    // Time of the most recent sign-in, and the sign-in before that (shown as "last logged in").
    private Instant lastLoginAt;
    private Instant previousLoginAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getSalt() { return salt; }
    public void setSalt(String salt) { this.salt = salt; }
    public String getHash() { return hash; }
    public void setHash(String hash) { this.hash = hash; }
    public String getAddressesJson() { return addressesJson; }
    public void setAddressesJson(String addressesJson) { this.addressesJson = addressesJson; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public Instant getPreviousLoginAt() { return previousLoginAt; }
    public void setPreviousLoginAt(Instant previousLoginAt) { this.previousLoginAt = previousLoginAt; }
}
