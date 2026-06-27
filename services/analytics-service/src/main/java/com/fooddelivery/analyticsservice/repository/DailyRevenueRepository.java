package com.fooddelivery.analyticsservice.repository;

import com.fooddelivery.analyticsservice.entity.DailyRevenue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface DailyRevenueRepository extends JpaRepository<DailyRevenue, Long> {

    Optional<DailyRevenue> findByDateAndRestaurantId(LocalDate date, Long restaurantId);

    List<DailyRevenue> findByDateBetweenOrderByDateAsc(LocalDate from, LocalDate to);

    @Query("SELECT SUM(d.totalRevenue) FROM DailyRevenue d WHERE d.date BETWEEN :from AND :to")
    java.math.BigDecimal sumRevenueBetween(LocalDate from, LocalDate to);

    @Query("SELECT d FROM DailyRevenue d WHERE d.date = :date ORDER BY d.totalRevenue DESC")
    List<DailyRevenue> findTopRestaurantsByDate(LocalDate date);
}
