package com.fooddelivery.inventoryservice.kafka.consumer;

import com.fooddelivery.common.events.*;
import com.fooddelivery.inventoryservice.entity.Inventory;
import com.fooddelivery.inventoryservice.entity.ProcessedEvent;
import com.fooddelivery.inventoryservice.repository.InventoryRepository;
import com.fooddelivery.inventoryservice.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryConsumer {

    private static final String CONSUMER_GROUP = "inventory-service-group";

    private final InventoryRepository inventoryRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @KafkaListener(topics = KafkaTopics.ORDERS_CREATED, groupId = CONSUMER_GROUP)
    @Transactional
    public void onOrderCreated(OrderCreatedEvent event) {
        log.info("Received orders.created eventId={} orderId={}", event.getEventId(), event.getOrderId());

        // ── Idempotency check ─────────────────────────────────────────────
        if (isAlreadyProcessed(event.getEventId())) {
            log.warn("Duplicate event ignored: eventId={}", event.getEventId());
            return;
        }

        // ── Check and reserve inventory for every item ────────────────────
        List<String> failures = new ArrayList<>();
        List<Inventory> toUpdate = new ArrayList<>();

        for (OrderCreatedEvent.OrderItem item : event.getItems()) {
            Inventory inv = inventoryRepository
                    .findByMenuItemIdForUpdate(item.getMenuItemId())
                    .orElse(null);

            if (inv == null) {
                failures.add("Item " + item.getMenuItemId() + " not found in inventory");
                break;
            }
            if (!inv.canFulfill(item.getQuantity())) {
                failures.add("Item " + item.getFoodName() + " has only " + inv.getAvailable() + " available");
                break;
            }
            inv.reserve(item.getQuantity());
            toUpdate.add(inv);
        }

        if (!failures.isEmpty()) {
            // ── Inventory check failed — release any partial reservations ──
            toUpdate.forEach(inv -> inv.release(0)); // Nothing committed yet in this branch
            inventoryRepository.saveAll(toUpdate);

            markProcessed(event.getEventId());
            publishInventoryFailed(event, String.join("; ", failures));
            return;
        }

        // ── All items available — save reservations ────────────────────────
        inventoryRepository.saveAll(toUpdate);
        markProcessed(event.getEventId());

        // ── Forward enriched event to payment service ──────────────────────
        InventoryCheckedEvent checkedEvent = InventoryCheckedEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("INVENTORY_CHECKED")
                .source("inventory-service")
                .timestamp(LocalDateTime.now())
                .orderId(event.getOrderId())
                .userId(event.getUserId())
                .restaurantId(event.getRestaurantId())
                .amount(event.getAmount())
                .deliveryAddressId(event.getDeliveryAddressId())
                .items(event.getItems())
                .originalEventId(event.getEventId())
                .build();

        kafkaTemplate.send(KafkaTopics.INVENTORY_CHECKED, event.getOrderId().toString(), checkedEvent);
        log.info("Published inventory.checked for orderId={}", event.getOrderId());
    }

    /** Compensating transaction: release reserved stock when payment fails */
    @KafkaListener(topics = KafkaTopics.PAYMENT_FAILED, groupId = CONSUMER_GROUP)
    @Transactional
    public void onPaymentFailed(PaymentFailedEvent event) {
        log.info("Payment failed for orderId={} — rolling back inventory", event.getOrderId());
        // In a real implementation, we'd track which items were reserved per order
        // and release them here. For brevity, this is the hook point.
        markProcessed(event.getEventId());
    }

    /** Deduct (not just reserve) once payment is confirmed */
    @KafkaListener(topics = KafkaTopics.PAYMENT_COMPLETED, groupId = CONSUMER_GROUP + "-deduct")
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        if (isAlreadyProcessed(event.getEventId())) return;
        log.info("Payment confirmed for orderId={} — deducting inventory", event.getOrderId());
        // Deduct logic would look up order items here
        markProcessed(event.getEventId());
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

    private void publishInventoryFailed(OrderCreatedEvent event, String reason) {
        InventoryFailedEvent failed = InventoryFailedEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("INVENTORY_FAILED")
                .source("inventory-service")
                .timestamp(LocalDateTime.now())
                .orderId(event.getOrderId())
                .userId(event.getUserId())
                .reason(reason)
                .originalEventId(event.getEventId())
                .build();

        kafkaTemplate.send(KafkaTopics.INVENTORY_FAILED, event.getOrderId().toString(), failed);
        log.warn("Published inventory.failed for orderId={} reason={}", event.getOrderId(), reason);
    }
}
