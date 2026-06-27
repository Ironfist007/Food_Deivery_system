package com.fooddelivery.deliveryservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "deliveries")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Delivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long orderId;

    private Long driverId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    @Builder.Default
    private DeliveryStatus status = DeliveryStatus.SEARCHING;

    @Column(precision = 10, scale = 8)
    private BigDecimal pickupLat;
    @Column(precision = 11, scale = 8)
    private BigDecimal pickupLng;

    @Column(precision = 10, scale = 8)
    private BigDecimal dropLat;
    @Column(precision = 11, scale = 8)
    private BigDecimal dropLng;

    private Integer estimatedMinutes;

    private LocalDateTime assignedAt;
    private LocalDateTime pickedUpAt;
    private LocalDateTime deliveredAt;

    @CreationTimestamp
    private LocalDateTime createdAt;

    public enum DeliveryStatus { SEARCHING, ASSIGNED, PICKED_UP, DELIVERED, FAILED }
}
