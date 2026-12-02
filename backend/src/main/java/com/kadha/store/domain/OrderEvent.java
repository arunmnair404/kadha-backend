package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;

// One step in an order's history, shown on the tracking page.
@Entity
@Table(name = "order_events")
public class OrderEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_number")
    private StoreOrder order;

    @Column(length = 30)
    private String status;

    @Column(name = "event_at")
    private Instant at = Instant.now();

    public OrderEvent() {}
    public OrderEvent(StoreOrder order, String status) {
        this.order = order;
        this.status = status;
    }

    public Long getId() { return id; }
    public StoreOrder getOrder() { return order; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getAt() { return at; }
    public void setAt(Instant at) { this.at = at; }
}
