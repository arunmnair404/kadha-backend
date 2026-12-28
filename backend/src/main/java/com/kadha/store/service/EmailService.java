package com.kadha.store.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kadha.store.domain.EmailMessage;
import com.kadha.store.domain.SavedCart;
import com.kadha.store.repo.EmailRepository;
import com.kadha.store.repo.ProductRepository;
import com.kadha.store.repo.SavedCartRepository;
import com.kadha.store.repo.UserRepository;
import com.kadha.store.domain.AppUser;
import com.kadha.store.domain.StoreOrder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Email: builds the messages, keeps them in a queue, and sends them.
 * Sending happens only when kadha.mail.enabled=true. Otherwise messages are kept as "logged"
 * so you can read them in the admin panel.
 */
@Service
public class EmailService {

    private final EmailRepository emails;
    private final SavedCartRepository carts;
    private final UserRepository users;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean enabled;
    private final String from;
    private final String storeName;
    private final long abandonHours;
    private final String siteUrl;
    private final SecureRandom random = new SecureRandom();

    private final ProductRepository products;
    private final ObjectMapper json;

    public EmailService(EmailRepository emails, SavedCartRepository carts, UserRepository users,
                        ProductRepository products, ObjectMapper json,
                        ObjectProvider<JavaMailSender> mailSender,
                        @Value("${kadha.mail.enabled}") boolean enabled,
                        @Value("${kadha.mail.from}") String from,
                        @Value("${kadha.mail.store-name}") String storeName,
                        @Value("${kadha.mail.abandon-hours}") long abandonHours,
                        @Value("${kadha.site-url:https://kadhathevasthraedit.com}") String siteUrl) {
        this.siteUrl = siteUrl;
        this.emails = emails;
        this.carts = carts;
        this.users = users;
        this.products = products;
        this.json = json;
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.storeName = storeName;
        this.abandonHours = abandonHours;
    }

    // ---------- queueing ----------

    @Transactional
    public void enqueue(String to, String subject, String body) {
        enqueue(to, subject, body, null);
    }

    /** Queues an email with a plain-text body and an optional HTML version. */
    @Transactional
    public EmailMessage enqueue(String to, String subject, String body, String html) {
        if (to == null || !to.contains("@")) return null;
        EmailMessage m = new EmailMessage();
        m.setId(randomId());
        m.setToAddress(to);
        m.setSubject(subject);
        m.setBody(body);
        m.setHtmlBody(html);
        m.setStatus(enabled ? "queued" : "logged");
        EmailMessage saved = emails.save(m);
        // Send now, during the request. The background timer can't reliably reach the database on Cloud Run,
        // so anything left in the queue for it may never go out (this is what held back order confirmations).
        sendNow(saved);
        return saved;
    }

    /**
     * Sends one queued message right away, while the request is still running. The Cloud Run
     * background timer can't reliably reach the database, so order updates don't wait for it.
     * If this fails the message stays marked "failed" in the admin Emails tab.
     */
    @Transactional
    public void sendNow(EmailMessage m) {
        if (m == null || !enabled || !"queued".equals(m.getStatus())) return;
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) return;
        deliver(sender, m);
        emails.save(m);
    }

    private void deliver(JavaMailSender sender, EmailMessage m) {
        try {
            if (m.getHtmlBody() != null) {
                MimeMessage mime = sender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
                helper.setFrom(from);
                helper.setTo(m.getToAddress());
                helper.setSubject(m.getSubject());
                helper.setText(m.getBody(), m.getHtmlBody());
                sender.send(mime);
            } else {
                SimpleMailMessage msg = new SimpleMailMessage();
                msg.setFrom(from);
                msg.setTo(m.getToAddress());
                msg.setSubject(m.getSubject());
                msg.setText(m.getBody());
                sender.send(msg);
            }
            m.setStatus("sent");
            m.setSentAt(Instant.now());
        } catch (Exception e) {
            m.setStatus("failed");
            String err = String.valueOf(e.getMessage());
            m.setError(err.substring(0, Math.min(290, err.length())));
        }
    }

    private String randomId() {
        byte[] b = new byte[8];
        random.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    // ---------- messages ----------

    /** Opening lines for a pre-order confirmation: names the pieces and the expected dispatch date. */
    private String preorderOpening(StoreOrder o) {
        String names = o.getLines().stream().filter(l -> l.isPreorder()).map(l -> l.getName())
                .collect(java.util.stream.Collectors.joining(", "));
        String date = o.getExpectedDispatch() == null ? "to be confirmed"
                : o.getExpectedDispatch().format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.ENGLISH));
        return "Thank you for your pre-order of " + names + ". We've placed it with our weavers. Expected dispatch: "
                + date + ". We'll update you at every step.\n\n";
    }

    /** Staff alert sent when an order is placed. One email per configured address. */
    public void orderAlert(StoreOrder o, String to) {
        StringBuilder items = new StringBuilder();
        o.getLines().forEach(l -> items.append("  ").append(l.getName()).append(" × ").append(l.getQty())
                .append(l.isPreorder() ? " (pre-order)" : "").append("  ").append(rupees(l.getPrice() * l.getQty())).append("\n"));
        String body = "A new order has been placed on " + storeName + ".\n\n"
                + "Order number: " + o.getNumber() + (o.isPreorder() ? " (PRE-ORDER, dispatch by " + o.getExpectedDispatch() + ")" : "") + "\n"
                + "Customer: " + o.getCustomerName() + " · " + o.getCustomerEmail() + " · " + o.getCustomerPhone() + "\n"
                + "Deliver to: " + o.getCustomerLine() + ", " + (o.getCustomerCity() == null ? "" : o.getCustomerCity() + ", ")
                + (o.getCustomerState() == null ? "" : o.getCustomerState() + ", ") + "PIN " + o.getCustomerPin() + "\n\n"
                + items + "\nTotal: " + rupees(o.getTotal()) + "\n"
                + paymentLine(o) + "\n";
        enqueue(to, "New order " + o.getNumber() + " from " + o.getCustomerName(), body);
    }

    public void orderConfirmation(StoreOrder o) {
        StringBuilder items = new StringBuilder();
        o.getLines().forEach(l -> items.append("  ").append(l.getName()).append(" × ").append(l.getQty())
                .append("  ").append(rupees(l.getPrice() * l.getQty())).append("\n"));
        String opening = o.isPreorder()
                ? preorderOpening(o)
                : "Thank you for your order at " + storeName + ".\n\n";
        String body = opening
                + "Order number: " + o.getNumber() + "\n\n"
                + items
                + "\nSubtotal: " + rupees(o.getSubtotal())
                + (o.getDiscount() > 0 ? "\nCoupon " + o.getCouponCode() + ": −" + rupees(o.getDiscount()) : "")
                + (o.getGiftWrap() > 0 ? "\nGift wrap: " + rupees(o.getGiftWrap()) : "")
                + "\nDelivery: " + (o.getDelivery() > 0 ? rupees(o.getDelivery()) : "no charge")
                + "\nTotal: " + rupees(o.getTotal()) + "\n\n"
                + paymentLine(o) + "\n\n"
                + "You can follow your order with the order number and this email address on our tracking page.\n\n"
                + storeName;
        enqueue(o.getCustomerEmail(), "Order " + o.getNumber() + " received", body,
                EmailTemplates.order(o, storeName, siteUrl, heroImage(o)));
    }

    /** What the customer is told about payment: on hold until a payment id is recorded, received after. */
    static String paymentLine(StoreOrder o) {
        return o.getPaymentId() == null || o.getPaymentId().isEmpty()
                ? "Payment is on hold. Our team will contact you to complete payment before dispatch."
                : "Payment received. Thank you. We are preparing your order for dispatch.";
    }

    /** Full address of the first item's photo, or null if it has none. */
    private String heroImage(StoreOrder o) {
        for (var line : o.getLines()) {
            if (line.getProductId() == null) continue;
            String image = products.findById(line.getProductId()).map(p -> p.getImage()).orElse(null);
            if (image == null || image.isBlank()) continue;
            if (image.startsWith("http://") || image.startsWith("https://")) return image;
            return siteUrl + "/" + image.replaceFirst("^/+", "");
        }
        return null;
    }

    public void statusUpdate(StoreOrder o, String statusLabel) {
        String body = "Hello " + o.getCustomerName() + ",\n\n"
                + "Your order " + o.getNumber() + " is now: " + statusLabel + ".\n\n"
                + storeName;
        String html = EmailTemplates.status(o, statusLabel, storeName, siteUrl, heroImage(o));
        enqueue(o.getCustomerEmail(), "Order " + o.getNumber() + ": " + statusLabel, body, html);
    }

    /** Sent once an order is marked delivered: asks the customer to review the pieces from their account. */
    public void reviewRequest(StoreOrder o) {
        String items = o.getLines().stream().map(l -> l.getName()).collect(java.util.stream.Collectors.joining(", "));
        String body = "Hello " + o.getCustomerName() + ",\n\n"
                + "Your order " + o.getNumber() + " has been delivered. We hope you love " + items + ".\n\n"
                + "Would you share a few words about it? Reviews appear on the product page once they have been checked.\n\n"
                + "Write your review from your account: " + siteUrl + "/account\n\n"
                + storeName;
        enqueue(o.getCustomerEmail(), "How was your order " + o.getNumber() + "?", body);
    }

    public void welcome(AppUser u) {
        String body = "Hello " + u.getName() + ",\n\n"
                + "Welcome to " + storeName + ". Your account is ready.\n\n"
                + "Your bag is saved between visits, and you can track orders from your account.\n\n"
                + storeName;
        enqueue(u.getEmail(), "Welcome to " + storeName, body, EmailTemplates.welcome(u, storeName, siteUrl));
    }

    private void abandonedCartReminder(AppUser u, List<String> names) {
        String body = "Hello " + u.getName() + ",\n\n"
                + "You left these pieces in your bag:\n  " + String.join("\n  ", names) + "\n\n"
                + "They are still waiting for you at " + storeName + ".\n\n"
                + storeName;
        enqueue(u.getEmail(), "Your bag at " + storeName, body);
    }

    static String rupees(int n) {
        return "₹" + String.format(Locale.ENGLISH, "%,d", n);
    }

    // ---------- abandoned carts ----------

    @Transactional
    public void saveCart(AppUser u, List<Map<String, Object>> items) {
        SavedCart c = carts.findById(u.getId()).orElseGet(() -> {
            SavedCart n = new SavedCart();
            n.setUserId(u.getId());
            return n;
        });
        List<Map<String, Object>> clean = items.stream().limit(30).map(i -> Map.<String, Object>of(
                "id", String.valueOf(i.getOrDefault("id", "")),
                "qty", Math.max(1, Math.min(20, StoreService.intOf(i.get("qty"), 1))))).toList();
        c.setItemsJson(toJson(clean));
        c.setUpdatedAt(Instant.now());
        c.setReminded(false);
        carts.save(c);
    }

    @Transactional
    public void clearCart(String userId) {
        carts.deleteById(userId);
    }

    private static String toJson(List<Map<String, Object>> items) {
        return items.stream().map(i -> "{\"id\":\"" + i.get("id") + "\",\"qty\":" + i.get("qty") + "}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    // ---------- scheduled work ----------

    /** Every hour: queue a reminder for bags left behind for longer than the set number of hours. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    @Transactional
    public void queueAbandonedCartReminders() {
        Instant cutoff = Instant.now().minus(abandonHours, ChronoUnit.HOURS);
        for (SavedCart c : carts.findByRemindedFalseAndUpdatedAtBefore(cutoff)) {
            AppUser u = users.findById(c.getUserId()).orElse(null);
            if (u == null || c.getItemsJson().equals("[]")) continue;
            List<String> names = new ArrayList<>();
            try {
                List<Map<String, Object>> items = json.readValue(c.getItemsJson(), new TypeReference<List<Map<String, Object>>>() {});
                for (Map<String, Object> it : items) {
                    String name = products.findById(String.valueOf(it.get("id"))).map(p -> p.getName()).orElse(null);
                    if (name != null) names.add(name + " × " + it.get("qty"));
                }
            } catch (Exception e) {
                names.clear();
            }
            if (names.isEmpty()) continue;
            abandonedCartReminder(u, names);
            c.setReminded(true);
            carts.save(c);
        }
    }

    /** Every 30 seconds: send queued emails if a mail server is configured. */
    @Scheduled(fixedDelay = 30_000, initialDelay = 10_000)
    public void sendQueued() {
        if (!enabled) return;
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) return;
        for (EmailMessage m : emails.findByStatusOrderByCreatedAtAsc("queued")) {
            deliver(sender, m);
            emails.save(m);
        }
    }

    public List<EmailMessage> recent() {
        return emails.findTop100ByOrderByCreatedAtDesc();
    }

    public boolean isEnabled() {
        return enabled;
    }
}
