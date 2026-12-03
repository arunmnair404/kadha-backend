package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

// A signed-in customer's session token.
@Entity
@Table(name = "auth_tokens")
public class AuthToken {

    @Id
    @Column(length = 64)
    private String token;

    @Column(length = 20, nullable = false)
    private String userId;

    private Instant createdAt = Instant.now();

    // When the token was last used. Tokens idle too long are rejected and deleted.
    private Instant lastActiveAt = Instant.now();

    public AuthToken() {}
    public AuthToken(String token, String userId) {
        this.token = token;
        this.userId = userId;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getLastActiveAt() { return lastActiveAt; }
    public void setLastActiveAt(Instant lastActiveAt) { this.lastActiveAt = lastActiveAt; }
}
