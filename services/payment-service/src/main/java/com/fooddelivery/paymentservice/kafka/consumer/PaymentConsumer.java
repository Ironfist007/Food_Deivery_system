package com.fooddelivery.paymentservice.kafka.consumer;

import com.fooddelivery.common.events.*;
import com.fooddelivery.paymentservice.entity.Payment;
import com.fooddelivery.paymentservice.entity.ProcessedEvent;
import com.fooddelivery.paymentservice.repository.PaymentRepository;
import com.fooddelivery.paymentservice.repository.ProcessedEventRepository;
import com.fooddelivery.paymentservice.service.PaymentGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Kafka consumer for inventory.checked.
 *
 * MOCK mode:   full retry loop here, publishes payment.completed directly.
 * RAZORPAY:    creates Razorpay order (server-side), saves gatewayOrderId,
 *              sets status=PENDING_USER, then STOPS.
 *              payment.completed is published later by PaymentController.webhookHandler()
 *              when Razorpay fires the payment.captured webhook.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentConsumer {

    private static final String CONSUMER_GROUP = "payment-service-group";

    private final PaymentRepository paymentRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final PaymentGateway paymentGateway;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @Value("${payment.max-retries:3}")
    private int maxRetries;

    @Value("${payment.retry-delay-ms:2000}")
    private long retryDelayMs;

    @Value("${payment.mock-gateway:true}")
    private boolean mockGateway;

    @KafkaListener(topics = KafkaTopics.INVENTORY_CHECKED, groupId = CONSUMER_GROUP)
    public void onInventoryChecked(InventoryCheckedEvent event) {
        log.info("Received inventory.checked eventId={} orderId={} mode={}",
                event.getEventId(), event.getOrderId(), mockGateway ? "MOCK" : "RAZORPAY");

        // ── Idempotency check ─────────────────────────────────────────────────
        if (processedEventRepository.existsByEventIdAndConsumerGroup(event.getEventId(), CONSUMER_GROUP)) {
            log.warn("Duplicate event ignored: eventId={}", event.getEventId());
            return;
        }

        // ── Upsert payment record ─────────────────────────────────────────────
        Payment payment = paymentRepository.findByOrderId(event.getOrderId())
                .orElseGet(() -> paymentRepository.save(Payment.builder()
                        .orderId(event.getOrderId())
                        .eventId(event.getEventId())
                        .userId(event.getUserId())
                        .restaurantId(event.getRestaurantId())
                        .deliveryAddressId(event.getDeliveryAddressId())
                        .amount(event.getAmount())
                        .method(mockGateway ? "MOCK" : "RAZORPAY")
                        .status(Payment.PaymentStatus.PROCESSING)
                        .retryCount(0)
                        .build()));

        if (mockGateway) {
            processMock(event, payment);
        } else {
            processRazorpay(event, payment);
        }

        // ── Mark processed ────────────────────────────────────────────────────
        processedEventRepository.save(ProcessedEvent.builder()
                .eventId(event.getEventId()).consumerGroup(CONSUMER_GROUP).build());
    }

    // ── MOCK: full retry loop, publishes payment.completed immediately ─────────

    private void processMock(InventoryCheckedEvent event, Payment payment) {
        boolean success = false;
        String lastError = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            PaymentGateway.GatewayResult result =
                    paymentGateway.charge(event.getOrderId(), event.getAmount(), payment.getMethod());

            if (result.success()) {
                payment.setStatus(Payment.PaymentStatus.COMPLETED);
                payment.setGatewayPaymentId(result.gatewayPaymentId());
                paymentRepository.save(payment);
                publishCompleted(event, result.gatewayPaymentId());
                log.info("[MOCK] Payment COMPLETED orderId={} attempt={}", event.getOrderId(), attempt + 1);
                success = true;
                break;
            }

            lastError = result.failureReason();
            log.warn("[MOCK] Attempt {}/{} failed: {}", attempt + 1, maxRetries + 1, lastError);

            if (attempt < maxRetries) {
                long delay = retryDelayMs * (1L << attempt); // 2s, 4s, 8s
                try { Thread.sleep(delay); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt(); break;
                }
            }
        }

        if (!success) {
            failPayment(event, payment, lastError);
        }
    }

    // ── RAZORPAY: create order, save gatewayOrderId, wait for webhook ─────────

    private void processRazorpay(InventoryCheckedEvent event, Payment payment) {
        PaymentGateway.GatewayResult result =
                paymentGateway.charge(event.getOrderId(), event.getAmount(), payment.getMethod());

        if (result.success() && result.awaitingWebhook()) {
            // Razorpay order created — save the order ID and wait for webhook
            payment.setStatus(Payment.PaymentStatus.PENDING_USER);
            payment.setGatewayOrderId(result.gatewayOrderId());
            paymentRepository.save(payment);
            log.info("[RAZORPAY] Order created, awaiting customer payment. orderId={} rzpOrderId={}",
                    event.getOrderId(), result.gatewayOrderId());
            // Frontend polls GET /api/payments/order/{id} — when it sees
            // status=PENDING_USER and gatewayOrderId set, it opens Razorpay Checkout JS.

        } else if (!result.success()) {
            // Razorpay order creation itself failed (network error, bad credentials, etc.)
            log.error("[RAZORPAY] Order creation failed for orderId={}: {}", event.getOrderId(), result.failureReason());
            failPayment(event, payment, result.failureReason());
        }
    }

    // ── Shared helpers ─────────────────────────────────────────────────────────

    public void publishCompleted(InventoryCheckedEvent event, String gatewayPaymentId) {
        kafkaTemplate.send(KafkaTopics.PAYMENT_COMPLETED, event.getOrderId().toString(),
                PaymentCompletedEvent.builder()
                        .eventId(UUID.randomUUID()).eventType("PAYMENT_COMPLETED")
                        .source("payment-service").timestamp(LocalDateTime.now())
                        .orderId(event.getOrderId()).userId(event.getUserId())
                        .restaurantId(event.getRestaurantId())
                        .deliveryAddressId(event.getDeliveryAddressId())
                        .amount(event.getAmount())
                        .gatewayPaymentId(gatewayPaymentId)
                        .originalEventId(event.getEventId())
                        .build());
    }

    private void failPayment(InventoryCheckedEvent event, Payment payment, String reason) {
        payment.setStatus(Payment.PaymentStatus.FAILED);
        payment.setRetryCount(maxRetries);
        payment.setFailureReason(reason);
        paymentRepository.save(payment);

        kafkaTemplate.send(KafkaTopics.PAYMENT_FAILED, event.getOrderId().toString(),
                PaymentFailedEvent.builder()
                        .eventId(UUID.randomUUID()).eventType("PAYMENT_FAILED")
                        .source("payment-service").timestamp(LocalDateTime.now())
                        .orderId(event.getOrderId()).userId(event.getUserId())
                        .restaurantId(event.getRestaurantId())
                        .reason(reason).retryCount(maxRetries)
                        .originalEventId(event.getEventId())
                        .build());

        kafkaTemplate.send(KafkaTopics.PAYMENT_DLQ, event.getOrderId().toString(), event);
        log.error("Payment FAILED orderId={} reason={} → DLQ", event.getOrderId(), reason);
    }
}
