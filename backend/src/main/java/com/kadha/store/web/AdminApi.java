package com.kadha.store.web;

import com.kadha.store.service.ApiException;
import com.kadha.store.service.Page;
import com.kadha.store.service.SiteSettings;
import com.kadha.store.service.StoreService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Admin API used by /admin. Every call except login needs the admin token. */
@RestController
@RequestMapping("/api/admin")
public class AdminApi {

    private final StoreService store;
    private final com.kadha.store.service.EmailService email;

    public AdminApi(StoreService store, com.kadha.store.service.EmailService email) {
        this.store = store;
        this.email = email;
    }

    private void requireAdmin(String auth) {
        if (!store.isAdmin(Auth.token(auth))) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sign in to the admin panel first.");
        }
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        String token = store.adminLogin(String.valueOf(body.getOrDefault("username", "")), String.valueOf(body.getOrDefault("password", "")));
        var u = store.adminForToken(token);
        return Map.of("token", token, "name", u.getDisplayName(), "role", u.getRole(), "username", u.getUsername());
    }

    @GetMapping("/staff")
    public java.util.List<Map<String, Object>> staff(@RequestHeader(value = "Authorization", required = false) String auth) {
        requireAdmin(auth);
        return store.listStaff();
    }

    @PostMapping("/staff")
    public Map<String, Object> addStaff(@RequestHeader(value = "Authorization", required = false) String auth,
                                        @RequestBody Map<String, Object> body) {
        requireOwner(auth);
        return store.createStaff(body);
    }

    @PutMapping("/staff/{id}/password")
    public Map<String, Object> staffPassword(@RequestHeader(value = "Authorization", required = false) String auth,
                                             @PathVariable String id, @RequestBody Map<String, Object> body) {
        requireOwner(auth);
        store.setStaffPassword(id, String.valueOf(body.getOrDefault("password", "")));
        return Map.of("ok", true);
    }

    @DeleteMapping("/staff/{id}")
    public Map<String, Object> removeStaff(@RequestHeader(value = "Authorization", required = false) String auth,
                                           @PathVariable String id) {
        requireOwner(auth);
        store.deleteStaff(id, store.adminForToken(Auth.token(auth)).getId());
        return Map.of("ok", true);
    }

    private void requireOwner(String auth) {
        requireAdmin(auth);
        if (!store.isOwner(Auth.token(auth))) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only an owner can manage staff accounts.");
        }
    }

    @GetMapping("/state")
    public Map<String, Object> state(@RequestHeader(value = "Authorization", required = false) String auth) {
        requireAdmin(auth);
        return store.adminState();
    }

    @GetMapping("/emails")
    public Map<String, Object> emails(@RequestHeader(value = "Authorization", required = false) String auth) {
        requireAdmin(auth);
        return Map.of(
                "sendingEnabled", email.isEnabled(),
                "emails", email.recent().stream().map(m -> Map.of(
                        "id", m.getId(), "to", m.getToAddress(), "subject", m.getSubject(),
                        "body", m.getBody() == null ? "" : m.getBody(), "status", m.getStatus(),
                        "error", m.getError() == null ? "" : m.getError(),
                        "createdAt", m.getCreatedAt().toString(),
                        "sentAt", m.getSentAt() == null ? "" : m.getSentAt().toString())).toList());
    }

    @PutMapping("/products/{id}")
    public Map<String, Object> saveProduct(@RequestHeader(value = "Authorization", required = false) String auth,
                                           @PathVariable String id, @RequestBody Map<String, Object> body) {
        requireAdmin(auth);
        return store.saveProduct(id, body);
    }

    @DeleteMapping("/products/{id}")
    public Map<String, Object> deleteProduct(@RequestHeader(value = "Authorization", required = false) String auth,
                                             @PathVariable String id) {
        requireAdmin(auth);
        store.deleteProduct(id);
        return Map.of("ok", true);
    }

    @PutMapping("/orders/{number}/unable-to-source")
    public Map<String, Object> unableToSource(@RequestHeader(value = "Authorization", required = false) String auth,
                                              @PathVariable String number) {
        requireAdmin(auth);
        return store.unableToSource(number);
    }

    @PutMapping("/orders/{number}")
    public Map<String, Object> setStatus(@RequestHeader(value = "Authorization", required = false) String auth,
                                         @PathVariable String number, @RequestBody Map<String, Object> body) {
        requireAdmin(auth);
        Object tracking = body.get("trackingNumber");
        Object courier = body.get("courier");
        return store.setOrderStatus(number, String.valueOf(body.getOrDefault("status", "")),
                tracking == null ? null : String.valueOf(tracking),
                courier == null ? null : String.valueOf(courier));
    }

    @PutMapping("/reviews/{id}/x")
    public Map<String, Object> approve(@RequestHeader(value = "Authorization", required = false) String auth,
                                       @PathVariable String id, @RequestBody Map<String, Object> body) {
        requireAdmin(auth);
        store.setReviewApproved(id, Boolean.TRUE.equals(body.get("approved")) || "true".equals(String.valueOf(body.get("approved"))));
        return Map.of("ok", true);
    }

    @DeleteMapping("/reviews/{id}/x")
    public Map<String, Object> deleteReview(@RequestHeader(value = "Authorization", required = false) String auth,
                                            @PathVariable String id) {
        requireAdmin(auth);
        store.deleteReview(id);
        return Map.of("ok", true);
    }

    @PostMapping("/categories")
    public Map<String, Object> addCategory(@RequestHeader(value = "Authorization", required = false) String auth,
                                           @RequestBody Map<String, Object> body) {
        requireAdmin(auth);
        return Map.of("categories", store.addCategory(String.valueOf(body.getOrDefault("name", ""))));
    }

    @PostMapping("/collections")
    public Map<String, Object> addCollection(@RequestHeader(value = "Authorization", required = false) String auth,
                                             @RequestBody Map<String, Object> body) {
        requireAdmin(auth);
        return Map.of("collections", store.addCollection(String.valueOf(body.getOrDefault("name", ""))));
    }

    @PostMapping("/loom-batches")
    public Map<String, Object> addLoomBatch(@RequestHeader(value = "Authorization", required = false) String auth,
                                            @RequestBody Map<String, Object> body) {
        requireAdmin(auth);
        return Map.of("loomBatches", store.addLoomBatch(String.valueOf(body.getOrDefault("code", ""))));
    }

    @PutMapping("/settings")
    public SiteSettings saveSettings(@RequestHeader(value = "Authorization", required = false) String auth,
                                     @RequestBody SiteSettings body) {
        requireAdmin(auth);
        return store.saveSettings(body);
    }

    @PutMapping("/pages/{slug}")
    public Page savePage(@RequestHeader(value = "Authorization", required = false) String auth,
                         @PathVariable String slug, @RequestBody Page body) {
        requireAdmin(auth);
        return store.savePage(slug, body);
    }
}
