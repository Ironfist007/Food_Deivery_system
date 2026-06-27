package com.fooddelivery.paymentservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Mock payment gateway — simulates ~80% success rate.
 * Swap this out with a real Razorpay/Stripe client in production.
 */
@Component
@Slf4j
public class PaymentGateway {

    public record GatewayResult(boolean success, String gatewayPaymentId, String failureReason) {}

    public GatewayResult charge(Long orderId, BigDecimal amount, String method) {
        log.info("Charging orderId={} amount={} via {}", orderId, amount, method);

        // Simulate ~80% success
        boolean success = Math.random() > 0.2;

        if (success) {
            String paymentId = "pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            log.info("Payment gateway SUCCESS paymentId={}", paymentId);
            return new GatewayResult(true, paymentId, null);
        } else {
            String reason = "Insufficient funds or card declined (simulated)";
            log.warn("Payment gateway FAILED: {}", reason);
            return new GatewayResult(false, null, reason);
        }
    }
}
