package com.fooddelivery.paymentservice.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * PaymentGateway — switches between mock mode and real Razorpay based on config.
 *
 * MOCK mode  (payment.mock-gateway=true):
 *   - No Razorpay keys needed, ~80% success simulation.
 *   - Used for local development and demos.
 *
 * RAZORPAY mode (payment.mock-gateway=false):
 *   - Creates a Razorpay Order (server-side).
 *   - Returns the razorpay_order_id so the frontend can open Razorpay Checkout JS.
 *   - Actual payment confirmation comes via webhook (POST /api/payments/webhook).
 *   - The "success" returned here only means "order created successfully", NOT payment captured.
 */
@Component
@Slf4j
public class PaymentGateway {

    @Value("${payment.mock-gateway:true}")
    private boolean mockGateway;

    @Value("${razorpay.key-id:}")
    private String razorpayKeyId;

    @Value("${razorpay.key-secret:}")
    private String razorpayKeySecret;

    public record GatewayResult(
        boolean success,
        String gatewayOrderId,    // Razorpay order_id (rzp_order_xxx) — needed by frontend
        String gatewayPaymentId,  // Razorpay payment_id — set after webhook confirms capture
        String failureReason,
        boolean awaitingWebhook   // true = payment not yet captured, frontend must show checkout
    ) {}

    // ── Mock mode ─────────────────────────────────────────────────────────────

    public GatewayResult charge(Long orderId, BigDecimal amount, String method) {
        if (mockGateway) {
            return chargeMock(orderId, amount);
        } else {
            return createRazorpayOrder(orderId, amount);
        }
    }

    private GatewayResult chargeMock(Long orderId, BigDecimal amount) {
        log.info("[MOCK] Charging orderId={} amount={}", orderId, amount);
        boolean success = Math.random() > 0.2;
        if (success) {
            String paymentId = "pay_mock_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            log.info("[MOCK] Payment SUCCESS paymentId={}", paymentId);
            return new GatewayResult(true, null, paymentId, null, false);
        } else {
            log.warn("[MOCK] Payment FAILED");
            return new GatewayResult(false, null, null, "Card declined (simulated)", false);
        }
    }

    // ── Razorpay mode ─────────────────────────────────────────────────────────

    /**
     * Creates a Razorpay Order (server-side step 1 of 2).
     * Amount must be in paise (INR × 100).
     * Returns awaitingWebhook=true — payment is NOT captured yet.
     * The frontend uses the returned gatewayOrderId to open Razorpay Checkout JS.
     * Payment capture is confirmed via the webhook in PaymentController.
     */
    private GatewayResult createRazorpayOrder(Long orderId, BigDecimal amount) {
        try {
            RazorpayClient client = new RazorpayClient(razorpayKeyId, razorpayKeySecret);

            JSONObject options = new JSONObject();
            // Razorpay requires amount in smallest currency unit (paise for INR)
            options.put("amount", amount.multiply(BigDecimal.valueOf(100)).intValue());
            options.put("currency", "INR");
            options.put("receipt", "order_" + orderId);
            options.put("payment_capture", 1);  // auto-capture on payment

            JSONObject notes = new JSONObject();
            notes.put("food_delivery_order_id", orderId.toString());
            options.put("notes", notes);

            Order razorpayOrder = client.orders.create(options);
            String rzpOrderId = razorpayOrder.get("id");

            log.info("[RAZORPAY] Order created rzpOrderId={} for orderId={}", rzpOrderId, orderId);

            // Success here = Razorpay order created, NOT payment captured yet.
            // Frontend must open Razorpay Checkout with this order ID.
            // Payment capture confirmed via webhook.
            return new GatewayResult(true, rzpOrderId, null, null, true);

        } catch (Exception e) {
            log.error("[RAZORPAY] Failed to create order for orderId={}: {}", orderId, e.getMessage());
            return new GatewayResult(false, null, null,
                    "Razorpay order creation failed: " + e.getMessage(), false);
        }
    }
}
