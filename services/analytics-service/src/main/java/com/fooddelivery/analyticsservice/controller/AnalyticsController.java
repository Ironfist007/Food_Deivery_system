package com.fooddelivery.analyticsservice.controller;

import com.fooddelivery.analyticsservice.entity.DailyRevenue;
import com.fooddelivery.analyticsservice.repository.AnalyticsEventRepository;
import com.fooddelivery.analyticsservice.repository.DailyRevenueRepository;
import com.fooddelivery.common.dto.ApiResponse;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsEventRepository eventRepository;
    private final DailyRevenueRepository revenueRepository;

    /** Total revenue + order count for a date range */
    @GetMapping("/revenue")
    public ResponseEntity<ApiResponse<RevenueReport>> getRevenue(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {

        List<DailyRevenue> rows = revenueRepository.findByDateBetweenOrderByDateAsc(from, to);
        BigDecimal total = rows.stream()
                .map(DailyRevenue::getTotalRevenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int totalOrders = rows.stream().mapToInt(DailyRevenue::getTotalOrders).sum();

        return ResponseEntity.ok(ApiResponse.success(RevenueReport.builder()
                .from(from).to(to)
                .totalRevenue(total)
                .totalOrders(totalOrders)
                .dailyBreakdown(rows)
                .build()));
    }

    /** Summary dashboard card — total events per type */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getSummary() {
        Map<String, Long> summary = Map.of(
            "orders_created",   countByType("ORDER_CREATED"),
            "payments_completed", countByType("PAYMENT_COMPLETED"),
            "payments_failed",  countByType("PAYMENT_FAILED"),
            "orders_cancelled", countByType("ORDER_CANCELLED"),
            "deliveries_completed", countByType("DELIVERY_COMPLETED")
        );
        return ResponseEntity.ok(ApiResponse.success(summary));
    }

    /** Top restaurants by completed order count */
    @GetMapping("/top-restaurants")
    public ResponseEntity<ApiResponse<List<Object[]>>> getTopRestaurants() {
        return ResponseEntity.ok(ApiResponse.success(eventRepository.findTopRestaurants()));
    }

    /** Today's revenue per restaurant */
    @GetMapping("/today")
    public ResponseEntity<ApiResponse<List<DailyRevenue>>> getToday() {
        List<DailyRevenue> today = revenueRepository.findTopRestaurantsByDate(LocalDate.now());
        return ResponseEntity.ok(ApiResponse.success(today));
    }

    // ── helpers ────────────────────────────────────────────────────────────

    private long countByType(String type) {
        return eventRepository.findByEventType(type).size();
    }

    @Data @Builder
    public static class RevenueReport {
        private LocalDate from;
        private LocalDate to;
        private BigDecimal totalRevenue;
        private int totalOrders;
        private List<DailyRevenue> dailyBreakdown;
    }
}
