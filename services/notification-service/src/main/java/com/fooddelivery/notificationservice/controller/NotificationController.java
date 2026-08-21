package com.fooddelivery.notificationservice.controller;

import com.fooddelivery.common.dto.ApiResponse;
import com.fooddelivery.notificationservice.entity.Notification;
import com.fooddelivery.notificationservice.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepository;

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<Notification>>> getUserNotifications(@PathVariable Long userId) {
        return ResponseEntity.ok(ApiResponse.success(
                notificationRepository.findByUserIdOrderByCreatedAtDesc(userId)));
    }

    @GetMapping("/order/{orderId}")
    public ResponseEntity<ApiResponse<List<Notification>>> getOrderNotifications(@PathVariable Long orderId) {
        return ResponseEntity.ok(ApiResponse.success(
                notificationRepository.findByOrderId(orderId)));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<String>> health() {
        return ResponseEntity.ok(ApiResponse.success("Notification Service is running"));
    }
}
