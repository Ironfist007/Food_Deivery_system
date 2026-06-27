package com.fooddelivery.analyticsservice.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "daily_revenue",
       uniqueConstraints = @UniqueConstraint(columnNames = {"date", "restaurant_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyRevenue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate date;

    private Long restaurantId;

    @Column(nullable = false)
    @Builder.Default
    private int totalOrders = 0;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal totalRevenue = BigDecimal.ZERO;
}
