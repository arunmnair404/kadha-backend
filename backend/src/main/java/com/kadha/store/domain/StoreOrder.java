package com.kadha.store.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class StoreOrder {

    @Id
    @Column(length = 20)
    private String number;

    @Column(length = 20)
    private String userId;

    @Column(length = 30, nullable = false)
    private String status;

    private int subtotal;
    private int discount;

    @Column(length = 20)
    private String couponCode;

    private int giftWrap;
    private int delivery;
    private int total;

    @Column(length = 80)
    private String customerName;
    @Column(length = 160)
    private String customerEmail;
    @Column(length = 20)
    private String customerPhone;
    @Column(length = 300)
    private String customerLine;
    @Column(length = 6)
    private String customerPin;
    @Column(length = 80)
    private String customerCity;
    @Column(length = 80)
    private String customerState;

    private Instant createdAt = Instant.now();

    // STANDARD or PREORDER. Null on older orders, which are standard.
    @Column(length = 20)
    private String orderType;
    // Expected dispatch date for a pre-order (order date + lead days).
    private java.time.LocalDate expectedDispatch;

    // Razorpay ids: the payment order created for this order, and the payment once it is verified.
    @Column(length = 64)
    private String razorpayOrderId;
    @Column(length = 64)
    private String paymentId;

    // Courier shipment details, added by staff when the parcel is sent.
    @Column(length = 60)
    private String trackingNumber;
    @Column(length = 40)
    private String courier;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("id ASC")
    private List<OrderLine> lines = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("at ASC")
    private List<OrderEvent> timeline = new ArrayList<>();

    public String getNumber() { return number; }
    public void setNumber(String number) { this.number = number; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getSubtotal() { return subtotal; }
    public void setSubtotal(int subtotal) { this.subtotal = subtotal; }
    public int getDiscount() { return discount; }
    public void setDiscount(int discount) { this.discount = discount; }
    public String getCouponCode() { return couponCode; }
    public void setCouponCode(String couponCode) { this.couponCode = couponCode; }
    public int getGiftWrap() { return giftWrap; }
    public void setGiftWrap(int giftWrap) { this.giftWrap = giftWrap; }
    public int getDelivery() { return delivery; }
    public void setDelivery(int delivery) { this.delivery = delivery; }
    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String v) { this.customerName = v; }
    public String getCustomerEmail() { return customerEmail; }
    public void setCustomerEmail(String v) { this.customerEmail = v; }
    public String getCustomerPhone() { return customerPhone; }
    public void setCustomerPhone(String v) { this.customerPhone = v; }
    public String getCustomerLine() { return customerLine; }
    public void setCustomerLine(String v) { this.customerLine = v; }
    public String getCustomerCity() { return customerCity; }
    public void setCustomerCity(String v) { this.customerCity = v; }
    public String getCustomerState() { return customerState; }
    public void setCustomerState(String v) { this.customerState = v; }
    public String getCustomerPin() { return customerPin; }
    public void setCustomerPin(String v) { this.customerPin = v; }
    public String getOrderType() { return orderType == null ? "STANDARD" : orderType; }
    public void setOrderType(String v) { this.orderType = v; }
    public boolean isPreorder() { return "PREORDER".equals(orderType); }
    public java.time.LocalDate getExpectedDispatch() { return expectedDispatch; }
    public void setExpectedDispatch(java.time.LocalDate v) { this.expectedDispatch = v; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public String getRazorpayOrderId() { return razorpayOrderId; }
    public void setRazorpayOrderId(String v) { this.razorpayOrderId = v; }
    public String getPaymentId() { return paymentId; }
    public void setPaymentId(String v) { this.paymentId = v; }
    public String getTrackingNumber() { return trackingNumber; }
    public void setTrackingNumber(String v) { this.trackingNumber = v; }
    public String getCourier() { return courier; }
    public void setCourier(String v) { this.courier = v; }
    public List<OrderLine> getLines() { return lines; }
    public void setLines(List<OrderLine> lines) { this.lines = lines; }
    public List<OrderEvent> getTimeline() { return timeline; }
    public void setTimeline(List<OrderEvent> timeline) { this.timeline = timeline; }
}
