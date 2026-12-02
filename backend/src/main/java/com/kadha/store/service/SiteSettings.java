package com.kadha.store.service;

import java.util.List;
import java.util.Map;

// Shop-wide settings, edited in the admin panel and stored as one JSON document.
public record SiteSettings(
        Sale sale,
        int giftWrapPrice,
        Map<String, Coupon> coupons,
        List<DeliveryZone> delivery) {

    public record Sale(String title, String endsAt) {}
    public record Coupon(int percent, boolean active) {}
    // prefix: the start of the PIN code (empty = default rate for every PIN).
    public record DeliveryZone(String prefix, String label, String days, int fee) {}

    public static SiteSettings defaults() {
        return new SiteSettings(
                new Sale("", ""),
                0,
                Map.of(),
                List.of(new DeliveryZone("", "All India", "To be confirmed", 0)));
    }
}
