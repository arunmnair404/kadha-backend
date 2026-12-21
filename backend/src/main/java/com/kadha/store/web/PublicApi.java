package com.kadha.store.web;

import com.kadha.store.domain.AppUser;
import com.kadha.store.service.ApiException;
import com.kadha.store.service.Page;
import com.kadha.store.service.Popularity;
import com.kadha.store.service.SiteSettings;
import com.kadha.store.service.StoreService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Public API used by the storefront pages. */
@RestController
@RequestMapping("/api")
public class PublicApi {

    private final StoreService store;

    private final Popularity popularity;

    public PublicApi(StoreService store, Popularity popularity) {
        this.store = store;
        this.popularity = popularity;
    }

    // ----- catalogue -----

    @GetMapping("/products")
    public List<Map<String, Object>> products() {
        return store.listProducts();
    }

    /** Top pieces by the last 30 days' activity: in stock, or sold within 7 days. */
    @GetMapping("/products/most-loved")
    public List<Map<String, Object>> mostLoved(@RequestParam(value = "limit", defaultValue = "6") int limit) {
        return store.mostLoved(limit);
    }

    /** Counts a page view ("view") or a wishlist add ("wish"). */
    @PostMapping("/products/{id}/events")
    public ResponseEntity<Void> event(@PathVariable String id, @RequestBody Map<String, String> body) {
        popularity.record(id, body.get("type"));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/products/{id}")
    public Map<String, Object> product(@PathVariable String id) {
        return store.productDetail(id);
    }


    // ----- accounts -----

    @PostMapping("/auth/register")
    public Map<String, Object> register(@RequestBody Map<String, Object> body) {
        return store.register(body);
    }

    @PostMapping("/auth/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        return store.login(body);
    }

    @PostMapping("/auth/logout")
    public Map<String, Object> logout(@RequestHeader(value = "Authorization", required = false) String auth) {
        store.logout(Auth.token(auth));
        return Map.of("ok", true);
    }

    @GetMapping("/me")
    public Map<String, Object> me(@RequestHeader(value = "Authorization", required = false) String auth) {
        return store.publicUser(signedIn(auth));
    }

    @PutMapping("/me/addresses")
    public Map<String, Object> addresses(@RequestHeader(value = "Authorization", required = false) String auth,
                                         @RequestBody Map<String, Object> body) {
        AppUser u = signedIn(auth);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> list = body.get("addresses") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        return store.saveAddresses(u, list);
    }

    @PutMapping("/me/cart")
    public Map<String, Object> saveBag(@RequestHeader(value = "Authorization", required = false) String auth,
                                       @RequestBody Map<String, Object> body) {
        AppUser u = signedIn(auth);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = body.get("items") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        store.saveBag(u, items);
        return Map.of("ok", true);
    }

    /** A signed-in customer reviews a piece from one of their delivered orders. */
    @PostMapping("/me/reviews")
    public Map<String, Object> customerReview(@RequestHeader(value = "Authorization", required = false) String auth,
                                              @RequestBody Map<String, Object> body) {
        return store.submitCustomerReview(signedIn(auth), body);
    }

    @GetMapping("/me/orders")
    public List<Map<String, Object>> myOrders(@RequestHeader(value = "Authorization", required = false) String auth) {
        return store.ordersFor(signedIn(auth).getId());
    }

    @PostMapping("/me/orders/{number}/cancel")
    public Map<String, Object> cancelPreorder(@RequestHeader(value = "Authorization", required = false) String auth,
                                              @PathVariable String number) {
        return store.cancelPreorder(signedIn(auth), number);
    }

    private AppUser signedIn(String auth) {
        AppUser u = store.userForToken(Auth.token(auth));
        if (u == null) throw new ApiException(HttpStatus.UNAUTHORIZED, "Not signed in.");
        return u;
    }

    // ----- bag, delivery and settings -----

    @PostMapping("/coupons/check")
    public Map<String, Object> coupon(@RequestBody Map<String, Object> body) {
        return store.checkCoupon(String.valueOf(body.getOrDefault("code", "")));
    }

    @GetMapping("/delivery")
    public Map<String, Object> delivery(@RequestParam(defaultValue = "") String pin) {
        return store.delivery(pin.trim());
    }

    @GetMapping("/settings")
    public Map<String, Object> settings() {
        SiteSettings s = store.getSettings();
        return Map.of("sale", s.sale(), "giftWrapPrice", s.giftWrapPrice(), "topBar", s.topBar());
    }

    @GetMapping("/pages/{slug}")
    public Page page(@PathVariable String slug) {
        Page p = store.getPage(slug);
        if (p == null) throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        return p;
    }

    // ----- orders -----

    @PostMapping("/orders")
    public ResponseEntity<Object> placeOrder(@RequestHeader(value = "Authorization", required = false) String auth,
                                             @RequestBody Map<String, Object> body) {
        AppUser u = store.userForToken(Auth.token(auth));
        return ResponseEntity201.created(store.placeOrder(body, u));
    }

    /** Called by the storefront after Razorpay Checkout succeeds. The signature is checked before the order is marked paid. */
    @PostMapping("/orders/{number}/payment")
    public Map<String, Object> verifyPayment(@PathVariable String number, @RequestBody Map<String, Object> body) {
        return store.verifyPayment(number, body);
    }

    /** Razorpay calls this after a payment is captured. The signature is checked against the raw body. */
    @PostMapping("/razorpay/webhook")
    public ResponseEntity<Void> razorpayWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody String rawBody) {
        store.razorpayWebhook(rawBody, signature);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/orders/track")
    public Map<String, Object> track(@RequestParam(defaultValue = "") String number,
                                     @RequestParam(defaultValue = "") String email) {
        return store.track(number, email);
    }
}
