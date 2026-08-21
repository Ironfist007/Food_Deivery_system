package com.fooddelivery.paymentservice.controller;

import com.fooddelivery.common.dto.ApiResponse;
import com.fooddelivery.common.events.InventoryCheckedEvent;
import com.fooddelivery.paymentservice.entity.Payment;
import com.fooddelivery.paymentservice.kafka.consumer.PaymentConsumer;
import com.fooddelivery.paymentservice.repository.PaymentRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {

    private final PaymentRepository paymentRepository;
    private final PaymentConsumer paymentConsumer;

    @Value("${razorpay.webhook-secret:}")
    private String webhookSecret;

    // ── Read endpoints (used by frontend + order-detail page) ─────────────────

    @GetMapping("/order/{orderId}")
    public ResponseEntity<ApiResponse<Payment>> getByOrder(@PathVariable Long orderId) {
        return paymentRepository.findByOrderId(orderId)
                .map(p -> ResponseEntity.ok(ApiResponse.success(p)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<ApiResponse<Payment>> getById(@PathVariable Long paymentId) {
        return paymentRepository.findById(paymentId)
                .map(p -> ResponseEntity.ok(ApiResponse.success(p)))
                .orElse(ResponseEntity.notFound().build());
    }

    // ── Razorpay Webhook ───────────────────────────────────────────────────────
    /**
     * Razorpay fires this POST when a payment is captured.
     *
     * Steps:
     *  1. Verify HMAC-SHA256 signature — reject anything that doesn't match.
     *  2. Check event type is "payment.captured".
     *  3. Find our payment row by razorpay order_id.
     *  4. Mark COMPLETED, save gatewayPaymentId.
     *  5. Publish payment.completed to Kafka → triggers delivery chain.
     *
     * Configure in Razorpay Dashboard:
     *   Settings → Webhooks → Add new webhook
     *   URL: https://your-domain/api/payments/webhook
     *   Events: payment.captured
     *   Secret: same as RAZORPAY_WEBHOOK_SECRET env var
     */
    @PostMapping("/webhook")
    public ResponseEntity<String> webhook(
            HttpServletRequest request,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody String rawBody) throws IOException {

        log.info("Razorpay webhook received");

        // ── 1. Verify signature ───────────────────────────────────────────────
        if (webhookSecret == null || webhookSecret.isBlank()) {
            log.warn("Webhook secret not configured — skipping signature check (dev mode)");
        } else {
            if (signature == null || !verifySignature(rawBody, signature)) {
                log.error("Webhook signature mismatch — rejecting");
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid signature");
            }
        }

        // ── 2. Parse body ─────────────────────────────────────────────────────
        // Simple JSON parsing without extra deps
        // Real production: use ObjectMapper
        if (!rawBody.contains("\"payment.captured\"") && !rawBody.contains("payment.captured")) {
            log.info("Webhook event is not payment.captured — ignoring");
            return ResponseEntity.ok("ignored");
        }

        ObjectMapper mapper = new ObjectMapper();

        JsonNode entity = mapper.readTree(rawBody)
                .path("payload")
                .path("payment")
                .path("entity");

        String razorpayPaymentId = entity.path("id").asText();
        String razorpayOrderId = entity.path("order_id").asText();

        BigDecimal amount = BigDecimal
                .valueOf(entity.path("amount").asLong())
                .divide(BigDecimal.valueOf(100));

        log.info("Webhook payment.captured: rzpPaymentId={} rzpOrderId={}", razorpayPaymentId, razorpayOrderId);

        if (razorpayOrderId == null) {
            log.error("Could not extract order_id from webhook body");
            return ResponseEntity.badRequest().body("Missing order_id");
        }

        // ── 3. Find our payment row by gatewayOrderId ─────────────────────────
        Payment payment = paymentRepository.findByGatewayOrderId(razorpayOrderId)
                .orElse(null);

        if (payment == null) {
            log.warn("No payment found for razorpayOrderId={}", razorpayOrderId);
            return ResponseEntity.ok("not found");
        }

        // ── 4. Idempotency — skip if already completed ────────────────────────
        if (payment.getStatus() == Payment.PaymentStatus.COMPLETED) {
            log.warn("Payment already COMPLETED for razorpayOrderId={} — duplicate webhook ignored", razorpayOrderId);
            return ResponseEntity.ok("already processed");
        }

        // ── 5. Update payment + fire Kafka event ──────────────────────────────
        payment.setStatus(Payment.PaymentStatus.COMPLETED);
        payment.setGatewayPaymentId(razorpayPaymentId);
        paymentRepository.save(payment);

        InventoryCheckedEvent syntheticEvent = InventoryCheckedEvent.builder()
                .eventId(payment.getEventId())
                .orderId(payment.getOrderId())
                .userId(payment.getUserId())
                .restaurantId(payment.getRestaurantId())
                .deliveryAddressId(payment.getDeliveryAddressId())
                .amount(amount)
                .build();

        paymentConsumer.publishCompleted(syntheticEvent, razorpayPaymentId);

        log.info("Webhook processed: payment COMPLETED orderId={} rzpPaymentId={}",
                payment.getOrderId(), razorpayPaymentId);

        return ResponseEntity.ok("ok");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /**
     * HMAC-SHA256 signature verification.
     * Razorpay signs with: HMAC_SHA256(rawBody, webhookSecret)
     */
    private boolean verifySignature(String payload, String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] computed = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String computedHex = HexFormat.of().formatHex(computed);
            return computedHex.equals(signature);
        } catch (Exception e) {
            log.error("Signature verification error", e);
            return false;
        }
    }

    /** Minimal JSON field extractor — avoids adding Jackson dependency just for this. */
}
