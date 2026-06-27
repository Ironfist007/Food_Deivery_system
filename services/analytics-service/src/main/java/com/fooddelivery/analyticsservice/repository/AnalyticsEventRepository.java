package com.fooddelivery.analyticsservice.repository;

import com.fooddelivery.analyticsservice.entity.AnalyticsEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public interface AnalyticsEventRepository extends JpaRepository<AnalyticsEvent, Long> {

    boolean existsByEventId(UUID eventId);

    List<AnalyticsEvent> findByEventType(String eventType);

    List<AnalyticsEvent> findByRestaurantId(Long restaurantId);

    @Query("SELECT a FROM AnalyticsEvent a WHERE a.occurredAt BETWEEN :from AND :to ORDER BY a.occurredAt DESC")
    List<AnalyticsEvent> findByDateRange(LocalDateTime from, LocalDateTime to);

    @Query("SELECT a.restaurantId, COUNT(a) as orderCount FROM AnalyticsEvent a " +
           "WHERE a.eventType = 'PAYMENT_COMPLETED' " +
           "GROUP BY a.restaurantId ORDER BY orderCount DESC")
    List<Object[]> findTopRestaurants();

    @Query("SELECT HOUR(a.occurredAt) as hour, COUNT(a) as cnt FROM AnalyticsEvent a " +
           "WHERE a.eventType = 'ORDER_CREATED' GROUP BY HOUR(a.occurredAt) ORDER BY hour")
    List<Object[]> findOrdersByHour();
}
