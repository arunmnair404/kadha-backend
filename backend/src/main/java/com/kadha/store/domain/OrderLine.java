package com.kadha.store.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "order_lines")
public class OrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_number")
    private StoreOrder order;

    @Column(length = 40)
    private String productId;

    @Column(length = 160)
    private String name;

    private int price;
    private int qty;

    // Pre-order line: the piece is not in stock and is sourced after the order is placed. Null on older rows.
    private Boolean preorder;

    public OrderLine() {}
    public OrderLine(StoreOrder order, String productId, String name, int price, int qty) {
        this.order = order;
        this.productId = productId;
        this.name = name;
        this.price = price;
        this.qty = qty;
    }

    public Long getId() { return id; }
    public StoreOrder getOrder() { return order; }
    public String getProductId() { return productId; }
    public String getName() { return name; }
    public int getPrice() { return price; }
    public int getQty() { return qty; }
    public boolean isPreorder() { return Boolean.TRUE.equals(preorder); }
    public void setPreorder(boolean v) { this.preorder = v; }
}
