package com.kadha.store.service;

import java.util.List;
import java.util.Map;

// Shop-wide settings, edited in the admin panel and stored as one JSON document.
public record SiteSettings(
        Sale sale,
        int giftWrapPrice,
        Map<String, Coupon> coupons,
        List<DeliveryZone> delivery,
        TopBar topBar,
        List<String> orderAlertEmails) {

    public SiteSettings {
        // Settings saved before the top bar existed have no topBar; fill in the original wording.
        if (topBar == null) topBar = TopBar.defaults();
        // Addresses that get an email each time an order is placed. Empty means no alerts.
        if (orderAlertEmails == null) orderAlertEmails = List.of();
    }

    public record Sale(String title, String endsAt) {}
    public record Coupon(int percent, boolean active) {}
    // prefix: the start of the PIN code (empty = default rate for every PIN).
    public record DeliveryZone(String prefix, String label, String days, int fee) {}

    // The rolling bar above the header. Empty fields fall back to the storefront's built-in wording.
    public record TopBar(String currency, String phone, String studio, String shippingNote,
                         String loomLabel, String loomLink) {
        public static TopBar defaults() {
            return new TopBar("INR (₹)", "+91 (0) 80 4920 1888", "Bespoke Drapery Studio",
                    "FREE SHIPPING ACROSS KERALA · DELIVERED IN 7 DAYS",
                    "Loom Visits", "#");
        }
    }

    public static SiteSettings defaults() {
        return new SiteSettings(
                new Sale("", ""),
                0,
                Map.of(),
                List.of(new DeliveryZone("", "All India", "7 days", 0)),
                TopBar.defaults(),
                List.of());
    }
}
