package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

// An email waiting to be sent, or already sent. Kept as a log for the admin panel.
@Entity
@Table(name = "emails")
public class EmailMessage {

    @Id
    @Column(length = 20)
    private String id;

    @Column(name = "to_address", length = 160, nullable = false)
    private String toAddress;

    @Column(length = 200, nullable = false)
    private String subject;

    @Column(length = 8000)
    private String body;

    // HTML version of the email. When empty, only the plain-text body is sent.
    @Column(length = 30000)
    private String htmlBody;

    // queued, sent, logged (no mail server set) or failed
    @Column(length = 20, nullable = false)
    private String status;

    @Column(length = 300)
    private String error;

    private Instant createdAt = Instant.now();
    private Instant sentAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getToAddress() { return toAddress; }
    public void setToAddress(String toAddress) { this.toAddress = toAddress; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getHtmlBody() { return htmlBody; }
    public void setHtmlBody(String htmlBody) { this.htmlBody = htmlBody; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getSentAt() { return sentAt; }
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
}
