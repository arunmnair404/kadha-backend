package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A photo uploaded from the admin panel. Stored in the database so it survives restarts and redeploys. */
@Entity
@Table(name = "stored_images")
public class StoredImage {

    @Id
    @Column(length = 20)
    private String id;

    @Column(length = 40, nullable = false)
    private String contentType;

    @Column(nullable = false, length = 6_000_000)
    private byte[] data;

    private Instant createdAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public byte[] getData() { return data; }
    public void setData(byte[] data) { this.data = data; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
