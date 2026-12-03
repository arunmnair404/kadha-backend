package com.kadha.store.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

/**
 * Talks to Razorpay: creates payment orders and checks the signature Razorpay Checkout returns.
 * Enabled only when both RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET are set.
 */
@Component
public class RazorpayClient {

    private static final String API = "https://api.razorpay.com/v1/orders";

    private final String keyId;
    private final String keySecret;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper json = new ObjectMapper();

    private final String webhookSecret;

    public RazorpayClient(@Value("${kadha.razorpay.key-id:}") String keyId,
                          @Value("${kadha.razorpay.key-secret:}") String keySecret,
                          @Value("${kadha.razorpay.webhook-secret:}") String webhookSecret) {
        this.keyId = keyId == null ? "" : keyId.trim();
        this.keySecret = keySecret == null ? "" : keySecret.trim();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
    }

    public boolean enabled() {
        return !keyId.isEmpty() && !keySecret.isEmpty();
    }

    public boolean webhookEnabled() {
        return !webhookSecret.isEmpty();
    }

    /** Razorpay signs the raw webhook body with the webhook secret (HMAC-SHA256, hex) and sends it in X-Razorpay-Signature. */
    public boolean verifyWebhookSignature(String rawBody, String signature) {
        if (!webhookEnabled() || rawBody == null || signature == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(rawBody.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    /** The public key id, which Checkout needs in the browser. */
    public String keyId() {
        return keyId;
    }

    /** Creates a Razorpay order for an amount in rupees. Returns Razorpay's order id. */
    public String createOrder(String receipt, int amountRupees) {
        try {
            String body = json.writeValueAsString(Map.of(
                    "amount", amountRupees * 100L,
                    "currency", "INR",
                    "receipt", receipt));
            String auth = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder(URI.create(API))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Online payment could not be started. Please try again.");
            }
            String id = json.readTree(res.body()).path("id").asText("");
            if (id.isEmpty()) throw new ApiException(HttpStatus.BAD_GATEWAY, "Online payment could not be started. Please try again.");
            return id;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Online payment could not be started. Please try again.");
        }
    }

    /** Razorpay signs "order_id|payment_id" with the key secret (HMAC-SHA256, hex). */
    public boolean verifySignature(String orderId, String paymentId, String signature) {
        if (!enabled() || orderId == null || paymentId == null || signature == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(keySecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8)));
            // Constant-time comparison.
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }
}
