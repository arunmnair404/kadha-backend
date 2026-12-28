package com.kadha.store.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kadha.store.domain.*;
import com.kadha.store.repo.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/** All store logic: products and stock, orders, accounts, reviews, settings and pages. */
@Service
public class StoreService {

    /** Order statuses in delivery order. "dispatched" is kept only so orders saved before shipping steps existed still load. */
    private static final String[] STATUSES = {"awaiting_payment", "processing", "packed", "shipped", "in_transit", "delivered", "cancelled", "dispatched",
            "preorder_placed", "sourcing", "received", "cancelled_refunded"};
    private static final Map<String, String> STATUS_LABEL = Map.ofEntries(
            Map.entry("awaiting_payment", "Order placed, payment on hold"),
            Map.entry("processing", "Being prepared by our artisans"),
            Map.entry("packed", "Packed and ready to ship"),
            Map.entry("shipped", "Shipped"),
            Map.entry("in_transit", "In transit"),
            Map.entry("dispatched", "Shipped"),
            Map.entry("delivered", "Delivered"),
            Map.entry("cancelled", "Cancelled"),
            Map.entry("preorder_placed", "Pre-order placed"),
            Map.entry("sourcing", "Sourcing from our weavers"),
            Map.entry("received", "Received, packing for dispatch"),
            Map.entry("cancelled_refunded", "Cancelled and refunded"));

    private final ProductRepository products;
    private final ReviewRepository reviews;
    private final UserRepository users;
    private final TokenRepository tokens;
    private final OrderRepository orders;
    private final SettingRepository settings;
    private final CategoryRepository categoryRows;

    /** Categories the store starts with. Only used when the categories table is empty. */
    private static final List<String> DEFAULT_CATEGORIES = List.of(
            "silk", "linen", "cotton", "organza", "tissue silk", "semi silk", "semi cotton", "tussar",
            "kanchi cotton", "chanderi", "jamdani", "banarasi", "georgette");
    private final ObjectMapper json;
    private final String adminPassword;
    private final EmailService mailer;
    private final SecureRandom random = new SecureRandom();
    private final AdminUserRepository admins;
    private final RazorpayClient razorpay;
    /** Staff sessions are kept in memory, each with the time it was last used. */
    private static final class AdminSession {
        final String userId;
        volatile Instant lastActive = Instant.now();
        AdminSession(String userId) { this.userId = userId; }
    }
    private final java.util.Map<String, AdminSession> adminSessions = new java.util.concurrent.ConcurrentHashMap<>();

    /** A signed-in session is ended after this long with no requests (kadha.idle-timeout-minutes, default 30). */
    private final Duration IDLE_TIMEOUT;
    /** How often a customer's last-active time is written to the database (avoids a write on every request). */
    private static final Duration ACTIVITY_WRITE_INTERVAL = Duration.ofMinutes(1);

    public StoreService(ProductRepository products, ReviewRepository reviews, UserRepository users,
                        TokenRepository tokens, OrderRepository orders, SettingRepository settings,
                        ObjectMapper json, @Value("${kadha.admin-password}") String adminPassword,
                        EmailService mailer, AdminUserRepository admins,
                        @Value("${kadha.idle-timeout-minutes:30}") long idleTimeoutMinutes,
                        RazorpayClient razorpay, CategoryRepository categoryRows) {
        this.categoryRows = categoryRows;
        this.IDLE_TIMEOUT = Duration.ofMinutes(idleTimeoutMinutes);
        this.razorpay = razorpay;
        this.mailer = mailer;
        this.admins = admins;
        this.products = products;
        this.reviews = reviews;
        this.users = users;
        this.tokens = tokens;
        this.orders = orders;
        this.settings = settings;
        this.json = json;
        this.adminPassword = adminPassword;
    }

    // ---------- helpers ----------

    String randomHex(int bytes) {
        byte[] b = new byte[bytes];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    static String clip(Object value, int max) {
        String s = value == null ? "" : String.valueOf(value).trim();
        return s.length() > max ? s.substring(0, max) : s;
    }

    static int intOf(Object value, int fallback) {
        if (value == null) return fallback;
        if (value instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(value).trim()); } catch (NumberFormatException e) { return fallback; }
    }

    static boolean boolOf(Object value) {
        return value != null && (Boolean.TRUE.equals(value) || "true".equalsIgnoreCase(String.valueOf(value)));
    }

    static String str(Map<String, Object> m, String key) {
        return m == null || m.get(key) == null ? "" : String.valueOf(m.get(key));
    }

    private static String hashPassword(String password, String saltHex) {
        try {
            byte[] salt = HexFormat.of().parseHex(saltHex);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 120_000, 256);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return HexFormat.of().formatHex(factory.generateSecret(spec).getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException("Password hashing failed", e);
        }
    }

    private static boolean sameText(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    // ---------- settings and pages ----------

    public SiteSettings getSettings() {
        return settings.findById("settings")
                .map(s -> read(s.getSettingValue(), SiteSettings.class))
                .orElseGet(SiteSettings::defaults);
    }

    @Transactional
    public SiteSettings saveSettings(SiteSettings value) {
        put("settings", write(value));
        return value;
    }

    /** Craft & loom collections the admin can pick for a piece: created collections plus any cluster already in use. */
    public List<String> collections() {
        Map<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String n : storedCollections()) byKey.putIfAbsent(n, n);
        for (Product p : products.findAll()) {
            String c = p.getCluster() == null ? "" : p.getCluster().trim();
            if (!c.isEmpty()) byKey.putIfAbsent(c, c);
        }
        return new ArrayList<>(byKey.values());
    }

    private List<String> storedCollections() {
        return settings.findById("collections")
                .map(s -> List.of(read(s.getSettingValue(), String[].class)))
                .orElse(List.of());
    }

    /** Fabric categories: the categories table plus any category already on a piece, without repeats. */
    public List<String> categories() {
        Map<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Category c : categoryRows.findAllByOrderByNameAsc()) byKey.putIfAbsent(c.getName(), c.getName());
        for (Product p : products.findAll()) {
            String c = p.getCategory() == null ? "" : p.getCategory().trim();
            if (!c.isEmpty()) byKey.putIfAbsent(c, c);
        }
        return new ArrayList<>(byKey.values());
    }

    /** Fills the categories table with the starting list, once, on first run. */
    @Transactional
    public void seedCategories() {
        if (categoryRows.count() > 0) return;
        for (String name : DEFAULT_CATEGORIES) categoryRows.save(new Category(randomHex(8), name));
    }

    @Transactional
    public List<String> addCategory(String name) {
        String clean = clip(name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT), 60);
        if (clean.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Give the category a name, e.g. semi cotton.");
        if (categories().stream().anyMatch(c -> c.equalsIgnoreCase(clean))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That category already exists.");
        }
        categoryRows.save(new Category(randomHex(8), clean));
        return categories();
    }

    /** Loom batch codes such as KDH-LMN-2026-01: batches created in the admin plus any code already on a piece. */
    public List<String> loomBatches() {
        Map<String, String> byKey = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (String n : storedLoomBatches()) byKey.putIfAbsent(n, n);
        for (Product p : products.findAll()) {
            String b = p.getLoomBatch() == null ? "" : p.getLoomBatch().trim();
            if (!b.isEmpty()) byKey.putIfAbsent(b, b);
        }
        return new ArrayList<>(byKey.values());
    }

    private List<String> storedLoomBatches() {
        return settings.findById("loomBatches")
                .map(s -> List.of(read(s.getSettingValue(), String[].class)))
                .orElse(List.of());
    }

    @Transactional
    public List<String> addLoomBatch(String code) {
        String clean = clip(code == null ? "" : code.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", ""), 60);
        if (clean.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Give the batch a code, e.g. KDH-LMN-2026-01.");
        if (!clean.matches("[A-Z0-9]+(-[A-Z0-9]+)*")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Use letters, numbers and dashes only, e.g. KDH-LMN-2026-01.");
        }
        if (loomBatches().stream().noneMatch(b -> b.equalsIgnoreCase(clean))) {
            List<String> next = new ArrayList<>(storedLoomBatches());
            next.add(clean);
            put("loomBatches", write(next));
        }
        return loomBatches();
    }

    @Transactional
    public List<String> addCollection(String name) {
        String clean = clip(name == null ? "" : name.trim().replaceAll("\\s+", " "), 120);
        if (clean.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Give the collection a name.");
        if (collections().stream().noneMatch(c -> c.equalsIgnoreCase(clean))) {
            List<String> next = new ArrayList<>(storedCollections());
            next.add(clean);
            put("collections", write(next));
        }
        return collections();
    }

    public Page getPage(String slug) {
        return settings.findById("page:" + slug).map(s -> read(s.getSettingValue(), Page.class)).orElse(null);
    }

    @Transactional
    public Page savePage(String slug, Page page) {
        put("page:" + slug, write(page));
        return page;
    }

    public Map<String, Page> allPages() {
        Map<String, Page> out = new LinkedHashMap<>();
        for (String slug : List.of("care", "returns", "shipping", "faq")) {
            out.put(slug, getPage(slug));
        }
        return out;
    }

    private void put(String key, String value) {
        settings.save(new SiteSetting(key, value));
    }

    private String write(Object value) {
        try { return json.writeValueAsString(value); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private <T> T read(String value, Class<T> type) {
        try { return json.readValue(value, type); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    // ---------- products ----------

    public List<Map<String, Object>> listProducts() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(SOLD_VISIBLE_DAYS));
        List<Product> visible = products.findAll().stream()
                .filter(p -> !(p.getStock() <= 0 && !p.isPreorderEnabled() && p.getSoldOutAt() != null && p.getSoldOutAt().isBefore(cutoff)))
                .sorted(Comparator.comparing(Product::getId)).toList();
        Set<String> loved = Popularity.topIds(visible, Popularity.MOST_LOVED_COUNT);
        return visible.stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>(productView(p));
            m.put("mostLoved", loved.contains(p.getId()));
            return m;
        }).toList();
    }

    /** Most loved pieces: in stock, or sold within the last 7 days (so the row can show them as sold). */
    public List<Map<String, Object>> mostLoved(int limit) {
        Instant cutoff = Instant.now().minus(Duration.ofDays(SOLD_VISIBLE_DAYS));
        return products.findAll().stream()
                .filter(p -> p.getPopularityScore() > 0)
                .filter(p -> p.getStock() > 0 || (p.getSoldOutAt() != null && !p.getSoldOutAt().isBefore(cutoff)))
                .sorted(Comparator.comparingDouble(Product::getPopularityScore).reversed().thenComparing(Product::getId))
                .limit(Math.max(1, Math.min(limit, 12)))
                .map(this::productView).toList();
    }

    /** How long a sold-out piece stays in the catalogue. */
    public static final int SOLD_VISIBLE_DAYS = 7;

    private static int similarity(Product a, Product b) {
        int score = 0;
        if (a.getCluster() != null && a.getCluster().equalsIgnoreCase(b.getCluster() == null ? "" : b.getCluster())) score += 4;
        if (a.getFabric() != null && a.getFabric().equalsIgnoreCase(b.getFabric() == null ? "" : b.getFabric())) score += 2;
        if (a.getOccasion() != null && a.getOccasion().equalsIgnoreCase(b.getOccasion() == null ? "" : b.getOccasion())) score += 1;
        return score;
    }

    public Map<String, Object> productDetail(String id) {
        Product p = products.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        Map<String, Object> out = new LinkedHashMap<>(productView(p));
        out.put("reviews", p.getReviews().stream().filter(Review::isApproved).map(this::reviewView).toList());
        // Similar pieces: same collection first, then same fabric and occasion. Only pieces that can be bought.
        List<Map<String, Object>> also = products.findAll().stream()
                .filter(x -> !x.getId().equals(p.getId()) && (x.getStock() > 0 || x.isPreorderEnabled()))
                .filter(x -> similarity(p, x) > 0)
                .sorted(Comparator.comparingInt((Product x) -> similarity(p, x)).reversed().thenComparing(Product::getId))
                .limit(4).map(this::productView).toList();
        out.put("alsoLike", also);
        return out;
    }

    Map<String, Object> productView(Product p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("category", p.getCategory());
        m.put("price", p.getPrice());
        m.put("stock", p.getStock());
        m.put("fabric", p.getFabric());
        m.put("weave", p.getWeave() == null ? "" : p.getWeave());
        m.put("weight", p.getWeight() == null ? "" : p.getWeight());
        m.put("pallu", p.getPallu() == null ? "" : p.getPallu());
        m.put("blouse", p.getBlouse() == null ? "" : p.getBlouse());
        m.put("cluster", p.getCluster() == null ? "" : p.getCluster());
        m.put("colour", p.getColour() == null ? "" : p.getColour());
        m.put("occasion", p.getOccasion() == null ? "" : p.getOccasion());
        m.put("loomBatch", p.getLoomBatch() == null ? "" : p.getLoomBatch());
        m.put("description", p.getDescription());
        m.put("image", p.getImage());
        m.put("photos", new ArrayList<>(p.getPhotos()));
        m.put("video", p.getVideo());
        m.put("createdAt", p.getCreatedAt() == null ? "" : p.getCreatedAt().toString());
        m.put("featured", p.isFeatured());
        m.put("bestseller", p.isBestseller());
        m.put("preorderEnabled", p.isPreorderEnabled());
        m.put("sareeLength", p.getSareeLength() == null ? "" : p.getSareeLength());
        m.put("preorderLeadDays", p.getPreorderLeadDays());
        m.put("popularityScore", p.getPopularityScore());
        m.put("featuredOrder", p.getFeaturedOrder());
        m.put("soldOutAt", p.getSoldOutAt() == null ? "" : p.getSoldOutAt().toString());
        // Every piece starts at 5 stars; once customers' reviews are approved, the average takes over.
        List<Review> approved = p.getReviews().stream().filter(Review::isApproved).toList();
        double avg = approved.stream().mapToInt(Review::getRating).average().orElse(5);
        m.put("rating", Math.round(avg * 10) / 10.0);
        m.put("reviewCount", approved.size());
        return m;
    }

    Map<String, Object> reviewView(Review r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("name", r.getName());
        m.put("rating", r.getRating());
        m.put("text", r.getText());
        m.put("photo", r.getPhoto());
        m.put("approved", r.isApproved());
        m.put("createdAt", r.getCreatedAt().toString());
        return m;
    }

    // ---------- accounts ----------

    @Transactional
    public Map<String, Object> register(Map<String, Object> body) {
        String email = str(body, "email").trim().toLowerCase(Locale.ROOT);
        String name = clip(body.get("name"), 80);
        String password = str(body, "password");
        if (name.isEmpty() || !email.contains("@") || password.length() < 8) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter your name, a valid email and a password of at least 8 characters.");
        }
        if (users.findByEmail(email).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
        AppUser u = new AppUser();
        u.setId(randomHex(6));
        u.setName(name);
        u.setEmail(email);
        u.setSalt(randomHex(16));
        u.setHash(hashPassword(password, u.getSalt()));
        u.setLastLoginAt(Instant.now());
        users.save(u);
        mailer.welcome(u);
        return Map.of("token", newToken(u), "user", publicUser(u));
    }

    /** Saves a signed-in customer's bag so we can remind them if they leave it behind. */
    @Transactional
    public void saveBag(AppUser u, List<Map<String, Object>> items) {
        if (items.isEmpty()) mailer.clearCart(u.getId());
        else mailer.saveCart(u, items);
    }

    @Transactional
    public Map<String, Object> login(Map<String, Object> body) {
        String email = str(body, "email").trim().toLowerCase(Locale.ROOT);
        AppUser u = users.findByEmail(email).orElse(null);
        if (u == null || !sameText(hashPassword(str(body, "password"), u.getSalt()), u.getHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Email or password is not right.");
        }
        // Keep the previous sign-in so the account can show when they last logged in before this visit.
        u.setPreviousLoginAt(u.getLastLoginAt());
        u.setLastLoginAt(Instant.now());
        users.save(u);
        return Map.of("token", newToken(u), "user", publicUser(u));
    }

    private String newToken(AppUser u) {
        String t = randomHex(24);
        tokens.save(new AuthToken(t, u.getId()));
        return t;
    }

    @Transactional
    public void logout(String token) {
        if (token != null && !token.isEmpty()) tokens.deleteById(token);
    }

    /** Returns the customer for a token. A token idle for IDLE_TIMEOUT is deleted and treated as signed out. */
    @Transactional
    public AppUser userForToken(String token) {
        if (token == null || token.isEmpty()) return null;
        AuthToken t = tokens.findById(token).orElse(null);
        if (t == null) return null;
        Instant now = Instant.now();
        Instant last = t.getLastActiveAt() != null ? t.getLastActiveAt() : t.getCreatedAt();
        if (Duration.between(last, now).compareTo(IDLE_TIMEOUT) > 0) {
            tokens.delete(t);
            return null;
        }
        if (Duration.between(last, now).compareTo(ACTIVITY_WRITE_INTERVAL) > 0) {
            t.setLastActiveAt(now);
            tokens.save(t);
        }
        return users.findById(t.getUserId()).orElse(null);
    }

    public Map<String, Object> publicUser(AppUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("name", u.getName());
        m.put("email", u.getEmail());
        m.put("addresses", addresses(u));
        m.put("lastLoginAt", u.getLastLoginAt() == null ? null : u.getLastLoginAt().toString());
        m.put("previousLoginAt", u.getPreviousLoginAt() == null ? null : u.getPreviousLoginAt().toString());
        return m;
    }

    private List<Map<String, Object>> addresses(AppUser u) {
        try {
            return json.readValue(u.getAddressesJson(), new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    @Transactional
    public Map<String, Object> saveAddresses(AppUser u, List<Map<String, Object>> list) {
        List<Map<String, Object>> cleaned = new ArrayList<>();
        for (Map<String, Object> a : list.stream().limit(5).toList()) {
            cleaned.add(Map.of(
                    "name", clip(a.get("name"), 80),
                    "phone", clip(a.get("phone"), 20),
                    "line", clip(a.get("line"), 300),
                    "city", clip(a.get("city"), 80),
                    "state", clip(a.get("state"), 80),
                    "pin", clip(a.get("pin"), 6)));
        }
        u.setAddressesJson(write(cleaned));
        users.save(u);
        return publicUser(u);
    }

    public List<Map<String, Object>> ordersFor(String userId) {
        Set<String> reviewed = new HashSet<>();
        for (Review r : reviews.findByUserId(userId)) {
            reviewed.add(r.getOrderNumber() + "|" + r.getProductId());
        }
        return orders.findByUserIdOrderByCreatedAtDesc(userId).stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>(orderView(o));
            // Each line says whether this customer has already reviewed that piece from this order.
            m.put("lines", o.getLines().stream().map(l -> {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("id", l.getProductId());
                x.put("name", l.getName());
                x.put("price", l.getPrice());
                x.put("qty", l.getQty());
                x.put("preorder", l.isPreorder());
                x.put("reviewed", reviewed.contains(o.getNumber() + "|" + l.getProductId()));
                return x;
            }).toList());
            return m;
        }).toList();
    }

    /** A customer reviews a piece from one of their delivered orders. The review waits for admin approval. */
    @Transactional
    public Map<String, Object> submitCustomerReview(AppUser u, Map<String, Object> body) {
        String number = clip(body.get("orderNumber"), 20);
        String productId = clip(body.get("productId"), 40);
        String text = clip(body.get("text"), 1000);
        int rating = intOf(body.get("rating"), 0);
        StoreOrder o = orders.findByNumber(number)
                .filter(x -> u.getId().equals(x.getUserId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));
        if (!"delivered".equals(o.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You can review a piece once your order has been delivered.");
        }
        if (o.getLines().stream().noneMatch(l -> productId.equals(l.getProductId()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This piece is not in that order.");
        }
        if (rating < 1 || rating > 5 || text.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please choose a rating and write a few words.");
        }
        if (reviews.existsByOrderNumberAndProduct_Id(number, productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You have already reviewed this piece.");
        }
        Product p = products.findById(productId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        Review r = new Review();
        r.setId(randomHex(8));
        r.setProduct(p);
        r.setOrderNumber(number);
        r.setUserId(u.getId());
        r.setName(clip(u.getName(), 80));
        r.setRating(rating);
        r.setText(text);
        r.setApproved(false);
        reviews.save(r);
        return Map.of("ok", true, "message", "Thank you. Your review will appear on the product page once it has been checked.");
    }

    // ---------- delivery and coupons ----------

    public Map<String, Object> delivery(String pin) {
        if (!pin.matches("\\d{6}")) throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a 6-digit PIN code.");
        SiteSettings s = getSettings();
        SiteSettings.DeliveryZone zone = s.delivery().stream()
                .filter(z -> z.prefix() != null && !z.prefix().isEmpty() && pin.startsWith(z.prefix()))
                .max(Comparator.comparingInt(z -> z.prefix().length()))
                .orElseGet(() -> s.delivery().stream()
                        .filter(z -> z.prefix() == null || z.prefix().isEmpty())
                        .findFirst()
                        .orElse(new SiteSettings.DeliveryZone("", "", "To be confirmed", 0)));
        return Map.of("pin", pin, "days", zone.days(), "fee", zone.fee(), "label", zone.label());
    }

    public Map<String, Object> checkCoupon(String code) {
        SiteSettings.Coupon c = getSettings().coupons().get(code.trim().toUpperCase(Locale.ROOT));
        if (c == null || !c.active()) return Map.of("valid", false);
        return Map.of("valid", true, "code", code.trim().toUpperCase(Locale.ROOT), "percent", c.percent());
    }

    // ---------- orders ----------

    @Transactional
    public synchronized Map<String, Object> placeOrder(Map<String, Object> body, AppUser user) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = body.get("items") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        @SuppressWarnings("unchecked")
        Map<String, Object> c = body.get("customer") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        if (items.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Your bag is empty.");
        String pin = str(c, "pin");
        if (clip(c.get("name"), 80).isEmpty() || !str(c, "email").contains("@")
                || clip(c.get("line"), 300).isEmpty() || !pin.matches("\\d{6}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter your name, email, delivery address and 6-digit PIN.");
        }

        // Check stock using prices from the server, then reserve it.
        List<Product> found = new ArrayList<>();
        List<Integer> quantities = new ArrayList<>();
        List<Boolean> pres = new ArrayList<>();
        for (Map<String, Object> it : items) {
            Product p = products.findById(str(it, "id")).orElseThrow(() ->
                    new ApiException(HttpStatus.BAD_REQUEST, "One of the pieces is no longer available."));
            int qty = Math.max(1, Math.min(20, intOf(it.get("qty"), 1)));
            // A sold-out piece with pre-order switched on is taken as a pre-order: no stock is needed.
            boolean pre = p.getStock() <= 0 && p.isPreorderEnabled();
            if (!pre && p.getStock() < qty) {
                throw new ApiException(HttpStatus.CONFLICT, p.getName() + " has only " + p.getStock() + " left.");
            }
            found.add(p);
            quantities.add(qty);
            pres.add(pre);
        }

        int subtotal = 0;
        for (int i = 0; i < found.size(); i++) subtotal += found.get(i).getPrice() * quantities.get(i);

        SiteSettings s = getSettings();
        int discount = 0;
        String coupon = null;
        String code = str(body, "coupon").trim().toUpperCase(Locale.ROOT);
        SiteSettings.Coupon c2 = s.coupons().get(code);
        if (!code.isEmpty() && c2 != null && c2.active()) {
            coupon = code;
            discount = Math.round(subtotal * c2.percent() / 100f);
        }
        int wrap = boolOf(body.get("giftWrap")) ? s.giftWrapPrice() : 0;
        int fee = intOf(delivery(pin).get("fee"), 0);
        int total = subtotal - discount + wrap + fee;

        StoreOrder order = new StoreOrder();
        order.setNumber(nextOrderNumber());
        order.setUserId(user == null ? null : user.getId());
        order.setStatus("awaiting_payment");
        order.setSubtotal(subtotal);
        order.setDiscount(discount);
        order.setCouponCode(coupon);
        order.setGiftWrap(wrap);
        order.setDelivery(fee);
        order.setTotal(total);
        order.setCustomerName(clip(c.get("name"), 80));
        order.setCustomerEmail(str(c, "email").trim().toLowerCase(Locale.ROOT));
        order.setCustomerPhone(clip(c.get("phone"), 20));
        order.setCustomerLine(clip(c.get("line"), 300));
        order.setCustomerPin(pin);
        order.setCustomerCity(clip(c.get("city"), 80));
        order.setCustomerState(clip(c.get("state"), 80));
        int leadDays = 0;
        for (int i = 0; i < found.size(); i++) {
            Product p = found.get(i);
            boolean pre = pres.get(i);
            if (pre) {
                leadDays = Math.max(leadDays, p.getPreorderLeadDays());
            } else {
                p.setStock(p.getStock() - quantities.get(i));
                if (p.getStock() == 0) p.setSoldOutAt(Instant.now());
                products.save(p);
            }
            OrderLine line = new OrderLine(order, p.getId(), p.getName(), p.getPrice(), quantities.get(i));
            line.setPreorder(pre);
            order.getLines().add(line);
        }
        if (pres.contains(true)) {
            order.setOrderType("PREORDER");
            order.setExpectedDispatch(LocalDate.now(ZoneId.of("Asia/Kolkata")).plusDays(leadDays));
        } else {
            order.setOrderType("STANDARD");
        }
        order.getTimeline().add(new OrderEvent(order, "awaiting_payment"));
        // Online payment: create the Razorpay order before saving. If that fails, the transaction rolls back (stock too).
        // The id must be set before save(): save() can return a new managed copy.
        if (razorpay.enabled()) order.setRazorpayOrderId(razorpay.createOrder(order.getNumber(), total));
        orders.save(order);
        // Staff alert: one email per configured address, whatever the payment state.
        for (String to : getSettings().orderAlertEmails()) mailer.orderAlert(order, to);
        if (user != null) mailer.clearCart(user.getId());

        if (razorpay.enabled()) {
            Map<String, Object> payment = Map.of(
                    "keyId", razorpay.keyId(),
                    "orderId", order.getRazorpayOrderId(),
                    "amount", total * 100,
                    "currency", "INR",
                    "name", order.getCustomerName(),
                    "email", order.getCustomerEmail(),
                    "phone", order.getCustomerPhone());
            // The confirmation email is sent once the payment is verified.
            return Map.of("ok", true, "order", orderView(order), "payment", payment,
                    "message", "Order created. Complete the payment to confirm it.");
        }

        mailer.orderConfirmation(order);
        return Map.of("ok", true, "order", orderView(order),
                "message", "Order received. Payment is on hold, and our team will contact you to complete it.");
    }

    /** Confirms a Razorpay payment after the customer pays in Checkout. Checks the signature before marking the order paid. */
    @Transactional
    public Map<String, Object> verifyPayment(String number, Map<String, Object> body) {
        StoreOrder o = orders.findByNumber(number.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "We could not find that order."));
        String orderId = str(body, "razorpay_order_id");
        String paymentId = str(body, "razorpay_payment_id");
        String signature = str(body, "razorpay_signature");
        if (o.getRazorpayOrderId() == null || !o.getRazorpayOrderId().equals(orderId)
                || !razorpay.verifySignature(orderId, paymentId, signature)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "We could not confirm your payment. Please contact us with your order number.");
        }
        if (!"awaiting_payment".equals(o.getStatus())) {
            // Already confirmed (for example, a retried request): nothing more to do.
            if (paymentId.equals(o.getPaymentId())) {
                return Map.of("ok", true, "order", orderView(o), "message", "Payment received. Thank you.");
            }
            throw new ApiException(HttpStatus.CONFLICT, "This order is no longer waiting for payment.");
        }
        markPaid(o, paymentId);
        return Map.of("ok", true, "order", orderView(o), "message", "Payment received. Thank you.");
    }

    /** Moves an order that is waiting for payment to "processing" and sends the confirmation email. */
    private void markPaid(StoreOrder o, String paymentId) {
        o.setPaymentId(paymentId);
        String next = o.isPreorder() ? "preorder_placed" : "processing";
        o.setStatus(next);
        o.getTimeline().add(new OrderEvent(o, next));
        orders.save(o);
        mailer.orderConfirmation(o);
    }

    /**
     * Razorpay webhook. Handles payment.captured so an order is still marked paid when the customer
     * closes the browser before the storefront confirms the payment. Other events are ignored.
     */
    @Transactional
    public void razorpayWebhook(String rawBody, String signature) {
        if (!razorpay.webhookEnabled()) throw new ApiException(HttpStatus.NOT_FOUND, "Not found");
        if (!razorpay.verifyWebhookSignature(rawBody, signature)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid signature.");
        }
        com.fasterxml.jackson.databind.JsonNode root;
        try {
            root = json.readTree(rawBody);
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid payload.");
        }
        if (!"payment.captured".equals(root.path("event").asText())) return;
        com.fasterxml.jackson.databind.JsonNode payment = root.path("payload").path("payment").path("entity");
        String orderId = payment.path("order_id").asText("");
        String paymentId = payment.path("id").asText("");
        if (orderId.isEmpty() || paymentId.isEmpty()) return;
        orders.findByRazorpayOrderId(orderId).ifPresent(o -> {
            if ("awaiting_payment".equals(o.getStatus())) markPaid(o, paymentId);
        });
    }

    private String nextOrderNumber() {
        int n = 100001 + (int) orders.count();
        while (orders.findByNumber("KD-" + n).isPresent()) n++;
        return "KD-" + n;
    }

    public Map<String, Object> track(String number, String email) {
        StoreOrder o = orders.findByNumber(number.trim().toUpperCase(Locale.ROOT))
                .filter(x -> x.getCustomerEmail().equalsIgnoreCase(email.trim()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "We could not find an order with that number and email."));
        return orderView(o);
    }

    Map<String, Object> orderView(StoreOrder o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("number", o.getNumber());
        m.put("status", o.getStatus());
        m.put("statusLabel", STATUS_LABEL.getOrDefault(o.getStatus(), o.getStatus()));
        m.put("orderType", o.getOrderType());
        m.put("expectedDispatch", o.getExpectedDispatch() == null ? "" : o.getExpectedDispatch().toString());
        m.put("lines", o.getLines().stream().map(l -> Map.of(
                "id", l.getProductId(), "name", l.getName(), "price", l.getPrice(), "qty", l.getQty(), "preorder", l.isPreorder())).toList());
        m.put("subtotal", o.getSubtotal());
        m.put("discount", o.getDiscount());
        m.put("couponCode", o.getCouponCode() == null ? "" : o.getCouponCode());
        m.put("giftWrap", o.getGiftWrap());
        m.put("delivery", o.getDelivery());
        m.put("total", o.getTotal());
        m.put("paymentId", o.getPaymentId() == null ? "" : o.getPaymentId());
        m.put("razorpayOrderId", o.getRazorpayOrderId() == null ? "" : o.getRazorpayOrderId());
        m.put("trackingNumber", o.getTrackingNumber() == null ? "" : o.getTrackingNumber());
        m.put("courier", o.getCourier() == null ? "" : o.getCourier());
        m.put("customer", Map.of(
                "name", o.getCustomerName(), "email", o.getCustomerEmail(), "phone", o.getCustomerPhone(),
                "line", o.getCustomerLine(), "pin", o.getCustomerPin(),
                "city", o.getCustomerCity() == null ? "" : o.getCustomerCity(),
                "state", o.getCustomerState() == null ? "" : o.getCustomerState()));
        m.put("timeline", o.getTimeline().stream().map(e -> Map.of(
                "status", e.getStatus(), "at", e.getAt().toString())).toList());
        m.put("createdAt", o.getCreatedAt().toString());
        return m;
    }

    // ---------- admin ----------

    /** Signs a staff member in with username and password. Returns the session token. */
    public String adminLogin(String username, String password) {
        AdminUser u = admins.findByUsername(username == null ? "" : username.trim().toLowerCase(Locale.ROOT)).orElse(null);
        if (u == null || !sameText(hashPassword(password == null ? "" : password, u.getSalt()), u.getHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Username or password is not right.");
        }
        String token = randomHex(24);
        adminSessions.put(token, new AdminSession(u.getId()));
        return token;
    }

    /** Returns the staff member for a token. A token idle for IDLE_TIMEOUT is removed and treated as signed out. */
    public AdminUser adminForToken(String token) {
        if (token == null || token.isEmpty()) return null;
        AdminSession s = adminSessions.get(token);
        if (s == null) return null;
        Instant now = Instant.now();
        if (Duration.between(s.lastActive, now).compareTo(IDLE_TIMEOUT) > 0) {
            adminSessions.remove(token);
            return null;
        }
        s.lastActive = now;
        return admins.findById(s.userId).orElse(null);
    }

    public boolean isAdmin(String token) {
        return adminForToken(token) != null;
    }

    public boolean isOwner(String token) {
        AdminUser u = adminForToken(token);
        return u != null && "owner".equals(u.getRole());
    }

    public List<Map<String, Object>> listStaff() {
        return admins.findAll().stream().sorted(Comparator.comparing(AdminUser::getUsername)).map(this::staffView).toList();
    }

    private Map<String, Object> staffView(AdminUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("name", u.getDisplayName());
        m.put("role", u.getRole());
        return m;
    }

    @Transactional
    public Map<String, Object> createStaff(Map<String, Object> body) {
        String username = str(body, "username").trim().toLowerCase(Locale.ROOT);
        String name = clip(body.get("name"), 80);
        String password = str(body, "password");
        String role = "owner".equals(str(body, "role")) ? "owner" : "editor";
        if (!username.matches("[a-z0-9._-]{3,40}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Username must be 3 to 40 letters, numbers, dots, dashes or underscores.");
        }
        if (password.length() < 8) throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters.");
        if (name.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Enter a name for this person.");
        if (admins.findByUsername(username).isPresent()) throw new ApiException(HttpStatus.CONFLICT, "That username is already taken.");
        AdminUser u = new AdminUser();
        u.setId(randomHex(6));
        u.setUsername(username);
        u.setDisplayName(name);
        u.setRole(role);
        u.setSalt(randomHex(16));
        u.setHash(hashPassword(password, u.getSalt()));
        admins.save(u);
        return staffView(u);
    }

    @Transactional
    public void setStaffPassword(String id, String password) {
        AdminUser u = admins.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        if (password == null || password.length() < 8) throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters.");
        u.setSalt(randomHex(16));
        u.setHash(hashPassword(password, u.getSalt()));
        admins.save(u);
    }

    @Transactional
    public void deleteStaff(String id, String actingId) {
        AdminUser u = admins.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        if (id.equals(actingId)) throw new ApiException(HttpStatus.BAD_REQUEST, "You cannot remove the account you are signed in with.");
        if ("owner".equals(u.getRole()) && admins.findAll().stream().filter(x -> "owner".equals(x.getRole())).count() <= 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Keep at least one owner account.");
        }
        admins.delete(u);
        adminSessions.values().removeIf(s -> id.equals(s.userId));
    }

    /** First run: create the owner account from ADMIN_PASSWORD (username "admin") if no staff exist. */
    @Transactional
    public void seedOwner(String password) {
        if (admins.count() > 0) return;
        AdminUser u = new AdminUser();
        u.setId(randomHex(6));
        u.setUsername("admin");
        u.setDisplayName("Owner");
        u.setRole("owner");
        u.setSalt(randomHex(16));
        u.setHash(hashPassword(password, u.getSalt()));
        admins.save(u);
    }

    public Map<String, Object> adminState() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("products", listProducts().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>(p);
            return m;
        }).toList());
        out.put("orders", orders.findAllByOrderByCreatedAtDesc().stream().map(this::orderView).toList());
        out.put("users", users.findAll().stream().map(this::publicUser).toList());
        out.put("staff", listStaff());
        out.put("settings", getSettings());
        out.put("pages", allPages());
        out.put("collections", collections());
        out.put("loomBatches", loomBatches());
        out.put("categories", categories());
        List<Map<String, Object>> rs = new ArrayList<>();
        for (Product p : products.findAll()) {
            for (Review r : p.getReviews()) {
                Map<String, Object> m = new LinkedHashMap<>(reviewView(r));
                m.put("productId", p.getId());
                m.put("productName", p.getName());
                rs.add(m);
            }
        }
        out.put("reviews", rs);
        return out;
    }

    @Transactional
    public Map<String, Object> saveProduct(String id, Map<String, Object> body) {
        String name = clip(body.get("name"), 160);
        if (name.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Name is required.");
        Product p = "new".equals(id) ? new Product() : products.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        if ("new".equals(id)) {
            p.setId("kd-" + randomHex(3));
            p.setCreatedAt(java.time.Instant.now());
        }
        p.setName(name);
        p.setCategory(clip(body.get("category"), 20).isEmpty() ? "silk" : clip(body.get("category"), 20));
        p.setPrice(Math.max(0, intOf(body.get("price"), 0)));
        int newStock = Math.max(0, intOf(body.get("stock"), 0));
        p.setStock(newStock);
        p.setSoldOutAt(newStock > 0 ? null : (p.getSoldOutAt() == null ? Instant.now() : p.getSoldOutAt()));
        p.setFeatured(boolOf(body.get("featured")));
        p.setBestseller(boolOf(body.get("bestseller")));
        p.setPreorderEnabled(boolOf(body.get("preorderEnabled")));
        p.setSareeLength(clip(body.get("sareeLength"), 80));
        p.setPreorderLeadDays(Math.max(1, Math.min(60, intOf(body.get("preorderLeadDays"), 12))));
        Object order = body.get("featuredOrder");
        p.setFeaturedOrder(order == null || String.valueOf(order).trim().isEmpty() ? null : intOf(order, 0));
        p.setFabric(clip(body.get("fabric"), 80));
        p.setWeave(clip(body.get("weave"), 120));
        p.setWeight(clip(body.get("weight"), 120));
        p.setPallu(clip(body.get("pallu"), 120));
        p.setBlouse(clip(body.get("blouse"), 120));
        p.setCluster(clip(body.get("cluster"), 120));
        p.setColour(clip(body.get("colour"), 60));
        p.setOccasion(clip(body.get("occasion"), 60));
        p.setLoomBatch(clip(body.get("loomBatch"), 60));
        p.setDescription(clip(body.get("description"), 2000));
        p.setImage(clip(body.get("image"), 500));
        p.setVideo(clip(body.get("video"), 500));
        List<String> photos = new ArrayList<>();
        if (body.get("photos") instanceof List<?> l) {
            for (Object x : l.stream().limit(12).toList()) photos.add(clip(x, 500));
        }
        p.setPhotos(photos);
        products.save(p);
        return productView(p);
    }

    @Transactional
    public void deleteProduct(String id) {
        products.deleteById(id);
    }

    /**
     * Updates an order's status and, when given, its courier details. A null tracking number leaves the
     * current one unchanged; an empty string clears it. The courier defaults to India Post when a number is set.
     */
    /** Puts an order's quantities back into stock and clears the sold-out date for pieces that are available again. */
    private void restoreStock(StoreOrder o) {
        for (OrderLine l : o.getLines()) {
            if (l.isPreorder()) continue; // pre-order pieces were never taken from stock
            products.findById(l.getProductId()).ifPresent(p -> {
                p.setStock(p.getStock() + l.getQty());
                if (p.getStock() > 0) p.setSoldOutAt(null);
                products.save(p);
            });
        }
    }

    /** Customer cancels a pre-order that has not been sourced yet. Refund is given back by the team. */
    @Transactional
    public Map<String, Object> cancelPreorder(AppUser u, String number) {
        StoreOrder o = orders.findByNumber(number).filter(x -> u.getId().equals(x.getUserId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found."));
        if (!o.isPreorder() || !"preorder_placed".equals(o.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This pre-order can no longer be cancelled online. Please contact us.");
        }
        moveToRefunded(o);
        return orderView(o);
    }

    /** Staff: the piece cannot be re-sourced. Marks the pre-order cancelled and refunded, and emails the customer. */
    @Transactional
    public Map<String, Object> unableToSource(String number) {
        StoreOrder o = orders.findByNumber(number).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        if (!o.isPreorder()) throw new ApiException(HttpStatus.BAD_REQUEST, "Only pre-orders can be marked unable to source.");
        if ("delivered".equals(o.getStatus()) || "cancelled_refunded".equals(o.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This order is already closed.");
        }
        moveToRefunded(o);
        return orderView(o);
    }

    private void moveToRefunded(StoreOrder o) {
        o.setStatus("cancelled_refunded");
        o.getTimeline().add(new OrderEvent(o, "cancelled_refunded"));
        orders.save(o);
        mailer.statusUpdate(o, STATUS_LABEL.get("cancelled_refunded"));
    }

    @Transactional
    public Map<String, Object> setOrderStatus(String number, String status, String trackingNumber, String courier) {
        StoreOrder o = orders.findByNumber(number).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        if (!Arrays.asList(STATUSES).contains(status)) throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown status.");
        if (trackingNumber != null) {
            String tn = trackingNumber.trim();
            if (tn.length() > 60) throw new ApiException(HttpStatus.BAD_REQUEST, "Tracking number is too long.");
            String c = courier == null ? "" : courier.trim();
            if (c.length() > 40) throw new ApiException(HttpStatus.BAD_REQUEST, "Courier name is too long.");
            o.setTrackingNumber(tn.isEmpty() ? null : tn);
            o.setCourier(tn.isEmpty() ? null : (c.isEmpty() ? "India Post" : c));
        }
        if (!status.equals(o.getStatus())) {
            // A cancelled order gives its pieces back to stock (stock was reserved when the order was placed).
            if ("cancelled".equals(status)) restoreStock(o);
            o.setStatus(status);
            o.getTimeline().add(new OrderEvent(o, status));
            orders.save(o);
            mailer.statusUpdate(o, STATUS_LABEL.getOrDefault(status, status));
            if ("delivered".equals(status)) mailer.reviewRequest(o);
        } else {
            orders.save(o);
        }
        return orderView(o);
    }

    @Transactional
    public void setReviewApproved(String id, boolean approved) {
        Review r = reviews.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Not found"));
        r.setApproved(approved);
        reviews.save(r);
    }

    @Transactional
    public void deleteReview(String id) {
        reviews.deleteById(id);
    }

    // Used by the seeder on first run.
    @Transactional
    public void seedProducts(List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            Product p = new Product();
            p.setId(str(row, "id"));
            p.setName(clip(row.get("name"), 160));
            p.setCategory(clip(row.get("category"), 20));
            p.setPrice(intOf(row.get("price"), 0));
            p.setStock(intOf(row.get("stock"), 0));
            p.setFabric(clip(row.get("fabric"), 80));
            p.setDescription(clip(row.get("description"), 2000));
            p.setImage(clip(row.get("image"), 500));
            p.setVideo(clip(row.get("video"), 500));
            List<String> photos = new ArrayList<>();
            if (row.get("photos") instanceof List<?> l) for (Object x : l) photos.add(clip(x, 500));
            p.setPhotos(photos);
            products.save(p);
        }
    }

    public boolean hasProducts() {
        return products.count() > 0;
    }

    public boolean hasSettings() {
        return settings.existsById("settings");
    }

    public void saveDefaults() {
        put("settings", write(SiteSettings.defaults()));
        for (String slug : List.of("care", "returns", "shipping", "faq")) {
            if (!settings.existsById("page:" + slug)) {
                put("page:" + slug, write(new Page(
                        Map.of("care", "Care guide", "returns", "Returns", "shipping", "Shipping", "faq", "Frequently asked questions").get(slug),
                        "DRAFT: this text is a placeholder. Replace it with your own wording in the admin panel.")));
            }
        }
    }

    public List<Map<String, Object>> readSeed(String path) {
        try {
            return json.readValue(new java.io.File(path), new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    public Instant now() { return Instant.now(); }

    public static Set<String> statusNames() {
        return Arrays.stream(STATUSES).collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
