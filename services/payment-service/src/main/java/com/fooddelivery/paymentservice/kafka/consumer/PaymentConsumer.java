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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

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

    @KafkaListener(topics = KafkaTopics.INVENTORY_CHECKED, groupId = CONSUMER_GROUP)
    @Transactional
    public void onInventoryChecked(InventoryCheckedEvent event) {
        log.info("Received inventory.checked eventId={} orderId={}", event.getEventId(), event.getOrderId());

        // ── Idempotency check ─────────────────────────────────────────────
        if (isAlreadyProcessed(event.getEventId())) {
            log.warn("Duplicate event ignored: eventId={}", event.getEventId());
            return;
        }

        // ── Upsert payment record ─────────────────────────────────────────
        Payment payment = paymentRepository.findByOrderId(event.getOrderId())
                .orElseGet(() -> Payment.builder()
                        .orderId(event.getOrderId())
                        .eventId(event.getEventId())
                        .amount(event.getAmount())
                        .method("MOCK")
                        .status(Payment.PaymentStatus.PROCESSING)
                        .retryCount(0)
                        .build());

        paymentRepository.save(payment);

        // ── Attempt payment with retry + exponential backoff ──────────────
        processPaymentWithRetry(payment, event);
        markProcessed(event.getEventId());
    }

    private void processPaymentWithRetry(Payment payment, InventoryCheckedEvent event) {
        int attempt = 0;

        while (attempt <= maxRetries) {
            PaymentGateway.GatewayResult result =
                    paymentGateway.charge(event.getOrderId(), event.getAmount(), payment.getMethod());

            if (result.success()) {
                // ── SUCCESS ───────────────────────────────────────────────
                payment.setStatus(Payment.PaymentStatus.COMPLETED);
                payment.setGatewayPaymentId(result.gatewayPaymentId());
                paymentRepository.save(payment);

                PaymentCompletedEvent completedEvent = PaymentCompletedEvent.builder()
                        .eventId(UUID.randomUUID())
                        .eventType("PAYMENT_COMPLETED")
                        .source("payment-service")
                        .timestamp(LocalDateTime.now())
                        .orderId(event.getOrderId())
                        .userId(event.getUserId())
                        .restaurantId(event.getRestaurantId())
                        .deliveryAddressId(event.getDeliveryAddressId())
                        .amount(event.getAmount())
                        .gatewayPaymentId(result.gatewayPaymentId())
                        .originalEventId(event.getEventId())
                        .build();

                kafkaTemplate.send(KafkaTopics.PAYMENT_COMPLETED,
                        event.getOrderId().toString(), completedEvent);
                log.info("Payment COMPLETED for orderId={} attempt={}", event.getOrderId(), attempt + 1);
                return;
            }

            attempt++;
            log.warn("Payment attempt {}/{} FAILED for orderId={}: {}",
                    attempt, maxRetries + 1, event.getOrderId(), result.failureReason());

            if (attempt <= maxRetries) {
                // Exponential backoff: 2s, 4s, 8s
                long delay = retryDelayMs * (1L << (attempt - 1));
                log.info("Retrying in {}ms (attempt {}/{})", delay, attempt + 1, maxRetries + 1);
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        // ── All retries exhausted — publish failure + send to DLQ ─────────
        payment.setStatus(Payment.PaymentStatus.FAILED);
        payment.setRetryCount(maxRetries);
        payment.setFailureReason("All " + (maxRetries + 1) + " attempts failed");
        paymentRepository.save(payment);

        PaymentFailedEvent failedEvent = PaymentFailedEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("PAYMENT_FAILED")
                .source("payment-service")
                .timestamp(LocalDateTime.now())
                .orderId(event.getOrderId())
                .userId(event.getUserId())
                .restaurantId(event.getRestaurantId())
                .reason(payment.getFailureReason())
                .retryCount(maxRetries)
                .originalEventId(event.getEventId())
                .build();

        kafkaTemplate.send(KafkaTopics.PAYMENT_FAILED, event.getOrderId().toString(), failedEvent);
        kafkaTemplate.send(KafkaTopics.PAYMENT_DLQ, event.getOrderId().toString(), event); // raw event to DLQ
        log.error("Payment FAILED after all retries for orderId={}. Sent to DLQ.", event.getOrderId());
    }

    private boolean isAlreadyProcessed(UUID eventId) {
        return processedEventRepository.existsByEventIdAndConsumerGroup(eventId, CONSUMER_GROUP);
    }

    private void markProcessed(UUID eventId) {
        processedEventRepository.save(ProcessedEvent.builder()
                .eventId(eventId)
                .consumerGroup(CONSUMER_GROUP)
                .build());
    }
}
