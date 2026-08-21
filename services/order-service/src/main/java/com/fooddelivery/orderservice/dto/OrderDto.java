package com.fooddelivery.orderservice.dto;

import com.fooddelivery.orderservice.entity.Order;
import com.fooddelivery.orderservice.entity.OrderItem;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

public class OrderDto {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateOrderRequest {
        @NotNull
        private Long restaurantId;

        @NotNull
        private Long deliveryAddressId;

        @NotEmpty
        @Valid
        private List<OrderItemRequest> items;

        private String couponCode;
        private String specialNotes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemRequest {
        @NotNull
        private Long menuItemId;

        @Min(1)
        private int quantity;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderResponse {
        private Long id;
        private UUID eventId;
        private Long userId;
        private Long restaurantId;
        private Order.OrderStatus status;
        private BigDecimal totalAmount;
        private BigDecimal deliveryFee;
        private BigDecimal discount;
        private String couponCode;
        private String specialNotes;
        private List<OrderItemResponse> items;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public static OrderResponse from(Order order) {
            return OrderResponse.builder()
                    .id(order.getId())
                    .eventId(order.getEventId())
                    .userId(order.getUserId())
                    .restaurantId(order.getRestaurantId())
                    .status(order.getStatus())
                    .totalAmount(order.getTotalAmount())
                    .deliveryFee(order.getDeliveryFee())
                    .discount(order.getDiscount())
                    .couponCode(order.getCouponCode())
                    .specialNotes(order.getSpecialNotes())
                    .items(order.getOrderItems().stream()
                            .map(OrderItemResponse::from)
                            .collect(Collectors.toList()))
                    .createdAt(order.getCreatedAt())
                    .updatedAt(order.getUpdatedAt())
                    .build();
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemResponse {
        private Long menuItemId;
        private String foodName;
        private int quantity;
        private BigDecimal unitPrice;
        private BigDecimal subtotal;

        public static OrderItemResponse from(OrderItem item) {
            return OrderItemResponse.builder()
                    .menuItemId(item.getMenuItemId())
                    .foodName(item.getFoodName())
                    .quantity(item.getQuantity())
                    .unitPrice(item.getUnitPrice())
                    .subtotal(item.getSubtotal())
                    .build();
        }
    }
}
