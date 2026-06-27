package com.fooddelivery.deliveryservice.controller;

import com.fooddelivery.common.dto.ApiResponse;
import com.fooddelivery.common.events.DeliveryEvent;
import com.fooddelivery.common.events.KafkaTopics;
import com.fooddelivery.deliveryservice.entity.Delivery;
import com.fooddelivery.deliveryservice.repository.DeliveryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/deliveries")
@RequiredArgsConstructor
@Slf4j
public class DeliveryController {

    private final DeliveryRepository deliveryRepository;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    @GetMapping("/order/{orderId}")
    public ResponseEntity<ApiResponse<Delivery>> getByOrder(@PathVariable Long orderId) {
        return deliveryRepository.findByOrderId(orderId)
                .map(d -> ResponseEntity.ok(ApiResponse.success(d)))
                .orElse(ResponseEntity.notFound().build());
    }

    /** Driver calls this when they pick up the order */
    @PutMapping("/{deliveryId}/pickup")
    public ResponseEntity<ApiResponse<Delivery>> markPickedUp(@PathVariable Long deliveryId) {
        return deliveryRepository.findById(deliveryId).map(d -> {
            d.setStatus(Delivery.DeliveryStatus.PICKED_UP);
            d.setPickedUpAt(LocalDateTime.now());
            Delivery saved = deliveryRepository.save(d);

            publishDeliveryEvent(saved, DeliveryEvent.DeliveryStatus.STARTED, KafkaTopics.DELIVERY_STARTED);
            return ResponseEntity.ok(ApiResponse.success("Order picked up", saved));
        }).orElse(ResponseEntity.notFound().build());
    }

    /** Driver calls this when they deliver the order */
    @PutMapping("/{deliveryId}/complete")
    public ResponseEntity<ApiResponse<Delivery>> markDelivered(@PathVariable Long deliveryId) {
        return deliveryRepository.findById(deliveryId).map(d -> {
            d.setStatus(Delivery.DeliveryStatus.DELIVERED);
            d.setDeliveredAt(LocalDateTime.now());
            Delivery saved = deliveryRepository.save(d);

            publishDeliveryEvent(saved, DeliveryEvent.DeliveryStatus.COMPLETED, KafkaTopics.DELIVERY_COMPLETED);
            return ResponseEntity.ok(ApiResponse.success("Order delivered", saved));
        }).orElse(ResponseEntity.notFound().build());
    }

    private void publishDeliveryEvent(Delivery d, DeliveryEvent.DeliveryStatus status, String topic) {
        DeliveryEvent event = DeliveryEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("DELIVERY_" + status.name())
                .source("delivery-service")
                .timestamp(LocalDateTime.now())
                .orderId(d.getOrderId())
                .driverId(d.getDriverId())
                .deliveryStatus(status)
                .originalEventId(null)
                .build();
        kafkaTemplate.send(topic, d.getOrderId().toString(), event);
        log.info("Published {} for orderId={}", topic, d.getOrderId());
    }
}
