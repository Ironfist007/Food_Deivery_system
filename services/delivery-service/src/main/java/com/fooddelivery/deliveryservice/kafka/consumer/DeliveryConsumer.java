package com.fooddelivery.deliveryservice.kafka.consumer;

import com.fooddelivery.common.events.*;
import com.fooddelivery.deliveryservice.entity.Delivery;
import com.fooddelivery.deliveryservice.entity.Driver;
import com.fooddelivery.deliveryservice.repository.DeliveryRepository;
import com.fooddelivery.deliveryservice.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class DeliveryConsumer {

    private static final String CONSUMER_GROUP = "delivery-service-group";

    private final DeliveryRepository deliveryRepository;
    private final DriverRepository driverRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @KafkaListener(topics = KafkaTopics.PAYMENT_COMPLETED, groupId = CONSUMER_GROUP)
    @Transactional
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        log.info("Received payment.completed — assigning driver for orderId={}", event.getOrderId());

        // Idempotency: skip if already created
        if (deliveryRepository.findByOrderId(event.getOrderId()).isPresent()) {
            log.warn("Delivery already exists for orderId={}", event.getOrderId());
            return;
        }

        // Find the nearest available driver (simplified: first available)
        Driver driver = driverRepository.findFirstByAvailableTrue()
                .orElseGet(() -> createMockDriver()); // Fallback for demo

        Delivery delivery = Delivery.builder()
                .orderId(event.getOrderId())
                .driverId(driver.getId())
                .status(Delivery.DeliveryStatus.ASSIGNED)
                .estimatedMinutes(30)
                .assignedAt(LocalDateTime.now())
                // Real coords would come from restaurant/address lookup
                .pickupLat(BigDecimal.valueOf(17.385044))
                .pickupLng(BigDecimal.valueOf(78.486671))
                .dropLat(BigDecimal.valueOf(17.395044))
                .dropLng(BigDecimal.valueOf(78.496671))
                .build();

        deliveryRepository.save(delivery);

        // Mark driver unavailable
        driver.setAvailable(false);
        driverRepository.save(driver);

        DeliveryEvent assignedEvent = DeliveryEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("DELIVERY_ASSIGNED")
                .source("delivery-service")
                .timestamp(LocalDateTime.now())
                .orderId(event.getOrderId())
                .userId(event.getUserId())
                .driverId(driver.getId())
                .driverName("Driver-" + driver.getId())
                .driverPhone("+91-9000000000")
                .deliveryStatus(DeliveryEvent.DeliveryStatus.ASSIGNED)
                .estimatedMinutes(30)
                .driverLat(driver.getCurrentLat())
                .driverLng(driver.getCurrentLng())
                .originalEventId(event.getEventId())
                .build();

        kafkaTemplate.send(KafkaTopics.DELIVERY_ASSIGNED, event.getOrderId().toString(), assignedEvent);
        log.info("Driver {} assigned to orderId={}", driver.getId(), event.getOrderId());
    }

    /** Demo helper — creates a seeded driver if none exist */
    private Driver createMockDriver() {
        Driver d = Driver.builder()
                .userId(1L)
                .vehicleType("BIKE")
                .vehicleNumber("TS09AB1234")
                .available(true)
                .currentLat(BigDecimal.valueOf(17.380044))
                .currentLng(BigDecimal.valueOf(78.480671))
                .build();
        return driverRepository.save(d);
    }
}
