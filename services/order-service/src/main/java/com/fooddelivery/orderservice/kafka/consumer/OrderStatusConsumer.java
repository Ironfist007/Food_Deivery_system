package com.fooddelivery.orderservice.kafka.consumer;

import com.fooddelivery.common.events.*;
import com.fooddelivery.orderservice.entity.Order;
import com.fooddelivery.orderservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderStatusConsumer {

    private final OrderRepository orderRepository;

    @KafkaListener(topics = KafkaTopics.INVENTORY_CHECKED, groupId = "order-service-group",
                   containerFactory = "kafkaListenerContainerFactory")
    @Transactional
    public void onInventoryChecked(InventoryCheckedEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.PAYMENT_PENDING, "inventory.checked");
    }

    @KafkaListener(topics = KafkaTopics.INVENTORY_FAILED, groupId = "order-service-group")
    @Transactional
    public void onInventoryFailed(InventoryFailedEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.CANCELLED, "inventory.failed");
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_COMPLETED, groupId = "order-service-group")
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.CONFIRMED, "payment.completed");
    }

    @KafkaListener(topics = KafkaTopics.PAYMENT_FAILED, groupId = "order-service-group")
    @Transactional
    public void onPaymentFailed(PaymentFailedEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.CANCELLED, "payment.failed");
    }

    @KafkaListener(topics = KafkaTopics.DELIVERY_ASSIGNED, groupId = "order-service-group")
    @Transactional
    public void onDeliveryAssigned(DeliveryEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.DRIVER_ASSIGNED, "delivery.assigned");
    }

    @KafkaListener(topics = KafkaTopics.DELIVERY_STARTED, groupId = "order-service-group")
    @Transactional
    public void onDeliveryStarted(DeliveryEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.OUT_FOR_DELIVERY, "delivery.started");
    }

    @KafkaListener(topics = KafkaTopics.DELIVERY_COMPLETED, groupId = "order-service-group")
    @Transactional
    public void onDeliveryCompleted(DeliveryEvent event) {
        updateStatus(event.getOrderId(), Order.OrderStatus.DELIVERED, "delivery.completed");
    }

    private void updateStatus(Long orderId, Order.OrderStatus newStatus, String topic) {
        orderRepository.findById(orderId).ifPresentOrElse(order -> {
            Order.OrderStatus old = order.getStatus();
            order.setStatus(newStatus);
            orderRepository.save(order);
            log.info("Order {} status updated {} -> {} via {}", orderId, old, newStatus, topic);
        }, () -> log.warn("Order {} not found when processing {}", orderId, topic));
    }
}
