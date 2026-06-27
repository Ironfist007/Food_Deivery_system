package com.fooddelivery.analyticsservice.kafka.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.analyticsservice.entity.AnalyticsEvent;
import com.fooddelivery.analyticsservice.entity.DailyRevenue;
import com.fooddelivery.analyticsservice.repository.AnalyticsEventRepository;
import com.fooddelivery.analyticsservice.repository.DailyRevenueRepository;
import com.fooddelivery.common.events.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class AnalyticsConsumer {

    private static final String GROUP = "analytics-service-group";

    private final AnalyticsEventRepository eventRepository;
    private final DailyRevenueRepository revenueRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaTopics.ORDERS_CREATED, groupId = GROUP)
    @Transactional
    public void onOrderCreated(OrderCreatedEvent event) {
        if (isDuplicate(event.getEventId())) return;
        persist(event.getEventId(), "ORDER_CREATED",
                event.getOrderId(), event.getUserId(), event.getRestaurantId(),
                event.getAmount(), toMap(event));
        log.debug("Analytics: ORDER_CREATED orderId={}", event.getOrderId());
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_COMPLETED, groupId = GROUP)
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        if (isDuplicate(event.getEventId())) return;
        persist(event.getEventId(), "PAYMENT_COMPLETED",
                event.getOrderId(), event.getUserId(), event.getRestaurantId(),
                event.getAmount(), toMap(event));

        // Upsert daily revenue
        DailyRevenue rev = revenueRepository
                .findByDateAndRestaurantId(LocalDate.now(), event.getRestaurantId())
                .orElseGet(() -> DailyRevenue.builder()
                        .date(LocalDate.now())
                        .restaurantId(event.getRestaurantId())
                        .totalOrders(0)
                        .totalRevenue(BigDecimal.ZERO)
                        .build());

        rev.setTotalOrders(rev.getTotalOrders() + 1);
        rev.setTotalRevenue(rev.getTotalRevenue().add(
                event.getAmount() != null ? event.getAmount() : BigDecimal.ZERO));
        revenueRepository.save(rev);
        log.debug("Analytics: PAYMENT_COMPLETED orderId={} revenue updated", event.getOrderId());
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_FAILED, groupId = GROUP)
    @Transactional
    public void onPaymentFailed(PaymentFailedEvent event) {
        if (isDuplicate(event.getEventId())) return;
        persist(event.getEventId(), "PAYMENT_FAILED",
                event.getOrderId(), event.getUserId(), event.getRestaurantId(),
                null, toMap(event));
    }

    @KafkaListener(topics = KafkaTopics.ORDERS_CANCELLED, groupId = GROUP)
    @Transactional
    public void onOrderCancelled(OrderCancelledEvent event) {
        if (isDuplicate(event.getEventId())) return;
        persist(event.getEventId(), "ORDER_CANCELLED",
                event.getOrderId(), event.getUserId(), event.getRestaurantId(),
                null, toMap(event));
    }

    @KafkaListener(topics = KafkaTopics.DELIVERY_COMPLETED, groupId = GROUP)
    @Transactional
    public void onDeliveryCompleted(DeliveryEvent event) {
        if (isDuplicate(event.getEventId())) return;
        persist(event.getEventId(), "DELIVERY_COMPLETED",
                event.getOrderId(), event.getUserId(), null,
                null, toMap(event));
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_FAILED, groupId = GROUP)
    @Transactional
    public void onInventoryFailed(InventoryFailedEvent event) {
        if (isDuplicate(event.getEventId())) return;
        persist(event.getEventId(), "INVENTORY_FAILED",
                event.getOrderId(), event.getUserId(), null,
                null, toMap(event));
    }

    // ── helpers ────────────────────────────────────────────────────────────

    private boolean isDuplicate(UUID eventId) {
        if (eventRepository.existsByEventId(eventId)) {
            log.warn("Analytics: duplicate event ignored eventId={}", eventId);
            return true;
        }
        return false;
    }

    private void persist(UUID eventId, String type, Long orderId, Long userId,
                         Long restaurantId, BigDecimal amount, Map<String, Object> payload) {
        eventRepository.save(AnalyticsEvent.builder()
                .eventId(eventId)
                .eventType(type)
                .orderId(orderId)
                .userId(userId)
                .restaurantId(restaurantId)
                .amount(amount)
                .payload(payload)
                .build());
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> toMap(Object obj) {
        try {
            return objectMapper.convertValue(obj, Map.class);
        } catch (Exception e) {
            return Map.of("error", "serialization failed");
        }
    }
}
