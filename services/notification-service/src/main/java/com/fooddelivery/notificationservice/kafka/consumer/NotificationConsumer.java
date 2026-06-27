package com.fooddelivery.notificationservice.kafka.consumer;

import com.fooddelivery.common.events.*;
import com.fooddelivery.notificationservice.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationConsumer {

    private static final String GROUP = "notification-service-group";

    private final NotificationService notificationService;

    // ── Order Created ──────────────────────────────────────────────────────

    @KafkaListener(topics = KafkaTopics.ORDERS_CREATED, groupId = GROUP)
    public void onOrderCreated(OrderCreatedEvent event) {
        log.info("Notifying: order {} created for userId={}", event.getOrderId(), event.getUserId());
        String msg = String.format(
            "Hi! Your order #%d has been placed successfully and is being reviewed. " +
            "Total: ₹%.2f", event.getOrderId(), event.getAmount());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Order Placed ✓", msg);
    }

    // ── Inventory Failed → Order Cancelled ────────────────────────────────

    @KafkaListener(topics = KafkaTopics.INVENTORY_FAILED, groupId = GROUP)
    public void onInventoryFailed(InventoryFailedEvent event) {
        log.info("Notifying: inventory failed for orderId={}", event.getOrderId());
        String msg = String.format(
            "Sorry! Your order #%d has been cancelled. Reason: %s. " +
            "No payment was charged.", event.getOrderId(), event.getReason());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Order Cancelled", msg);
    }

    // ── Payment Completed → Order Confirmed ───────────────────────────────

    @KafkaListener(topics = KafkaTopics.PAYMENT_COMPLETED, groupId = GROUP)
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        log.info("Notifying: payment completed for orderId={}", event.getOrderId());

        String emailBody = String.format(
            "Your payment of ₹%.2f for order #%d has been confirmed!\n\n" +
            "Payment ID: %s\n" +
            "Your food is being prepared. We'll notify you once a driver is assigned.",
            event.getAmount(), event.getOrderId(), event.getGatewayPaymentId());

        notificationService.sendEmail(event.getUserId(), event.getOrderId(),
            "user@example.com",   // real: fetch from user-service
            "Order Confirmed — Payment Received", emailBody);

        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Payment Confirmed ✓",
            String.format("₹%.2f paid for order #%d. Getting your food ready!",
                event.getAmount(), event.getOrderId()));
    }

    // ── Payment Failed ─────────────────────────────────────────────────────

    @KafkaListener(topics = KafkaTopics.PAYMENT_FAILED, groupId = GROUP)
    public void onPaymentFailed(PaymentFailedEvent event) {
        log.info("Notifying: payment failed for orderId={}", event.getOrderId());
        String msg = String.format(
            "Your payment for order #%d could not be processed after %d attempts. " +
            "Reason: %s. Please try again.",
            event.getOrderId(), event.getRetryCount() + 1, event.getReason());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Payment Failed", msg);
        notificationService.sendSms(event.getUserId(), event.getOrderId(),
            "+91-0000000000", msg);  // real: fetch phone from user-service
    }

    // ── Driver Assigned ────────────────────────────────────────────────────

    @KafkaListener(topics = KafkaTopics.DELIVERY_ASSIGNED, groupId = GROUP)
    public void onDeliveryAssigned(DeliveryEvent event) {
        log.info("Notifying: driver assigned for orderId={}", event.getOrderId());
        String msg = String.format(
            "Great news! Driver %s is on the way to pick up your order #%d. " +
            "Estimated delivery: %d minutes.",
            event.getDriverName(), event.getOrderId(), event.getEstimatedMinutes());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Driver Assigned 🛵", msg);
    }

    // ── Out for Delivery ───────────────────────────────────────────────────

    @KafkaListener(topics = KafkaTopics.DELIVERY_STARTED, groupId = GROUP)
    public void onDeliveryStarted(DeliveryEvent event) {
        log.info("Notifying: delivery started for orderId={}", event.getOrderId());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Your order is on the way! 🚀",
            String.format("Order #%d has been picked up and is heading your way!", event.getOrderId()));
    }

    // ── Delivered ─────────────────────────────────────────────────────────

    @KafkaListener(topics = KafkaTopics.DELIVERY_COMPLETED, groupId = GROUP)
    public void onDeliveryCompleted(DeliveryEvent event) {
        log.info("Notifying: delivery completed for orderId={}", event.getOrderId());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Delivered! Enjoy your meal 🍽️",
            String.format("Order #%d has been delivered. Bon appétit! Please rate your experience.",
                event.getOrderId()));
    }

    // ── Order Cancelled by User ────────────────────────────────────────────

    @KafkaListener(topics = KafkaTopics.ORDERS_CANCELLED, groupId = GROUP)
    public void onOrderCancelled(OrderCancelledEvent event) {
        log.info("Notifying: order cancelled for orderId={}", event.getOrderId());
        notificationService.sendPush(event.getUserId(), event.getOrderId(),
            "Order Cancelled",
            String.format("Your order #%d has been cancelled. Reason: %s.",
                event.getOrderId(), event.getReason()));
    }
}
