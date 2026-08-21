package com.fooddelivery.orderservice.service;

import com.fooddelivery.common.events.*;
import com.fooddelivery.orderservice.client.RestaurantClient;
import com.fooddelivery.orderservice.dto.OrderDto.*;
import com.fooddelivery.orderservice.entity.Order;
import com.fooddelivery.orderservice.entity.OrderItem;
import com.fooddelivery.orderservice.exception.OrderNotFoundException;
import com.fooddelivery.orderservice.kafka.producer.OrderEventProducer;
import com.fooddelivery.orderservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderEventProducer eventProducer;
    private final RestaurantClient restaurantClient;

    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {
        UUID eventId = UUID.randomUUID();

        // Fetch real prices and names from restaurant-service
        List<OrderItem> items = request.getItems().stream().map(itemReq -> {
            RestaurantClient.MenuItemInfo info = restaurantClient.getMenuItem(itemReq.getMenuItemId());
            BigDecimal subtotal = info.price().multiply(BigDecimal.valueOf(itemReq.getQuantity()));
            return OrderItem.builder()
                    .menuItemId(itemReq.getMenuItemId())
                    .foodName(info.name())
                    .quantity(itemReq.getQuantity())
                    .unitPrice(info.price())
                    .subtotal(subtotal)
                    .build();
        }).collect(Collectors.toList());

        BigDecimal total = items.stream()
                .map(OrderItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Order order = Order.builder()
                .eventId(eventId)
                .userId(userId)
                .restaurantId(request.getRestaurantId())
                .deliveryAddressId(request.getDeliveryAddressId())
                .status(Order.OrderStatus.PENDING)
                .totalAmount(total)
                .deliveryFee(BigDecimal.valueOf(30.00))
                .couponCode(request.getCouponCode())
                .discount(BigDecimal.ZERO)
                .specialNotes(request.getSpecialNotes())
                .build();

        items.forEach(item -> item.setOrder(order));
        order.getOrderItems().addAll(items);

        Order saved = orderRepository.save(order);
        log.info("Order created id={} userId={} total={}", saved.getId(), userId, total);

        OrderCreatedEvent event = OrderCreatedEvent.builder()
                .eventId(eventId)
                .eventType("ORDER_CREATED")
                .source("order-service")
                .timestamp(LocalDateTime.now())
                .orderId(saved.getId())
                .userId(userId)
                .restaurantId(request.getRestaurantId())
                .amount(total.add(saved.getDeliveryFee()))
                .couponCode(request.getCouponCode())
                .deliveryAddressId(request.getDeliveryAddressId())
                .items(items.stream().map(i -> new OrderCreatedEvent.OrderItem(
                        i.getMenuItemId(), i.getFoodName(), i.getQuantity(), i.getUnitPrice()
                )).collect(Collectors.toList()))
                .build();

        eventProducer.publishOrderCreated(event);

        saved.setStatus(Order.OrderStatus.INVENTORY_CHECKING);
        orderRepository.save(saved);

        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(Long orderId) {
        return OrderResponse.from(findById(orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getUserOrders(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(OrderResponse::from).collect(Collectors.toList());
    }

    @Transactional
    public OrderResponse cancelOrder(Long orderId, Long userId) {
        Order order = findById(orderId);
        if (!order.getUserId().equals(userId))
            throw new IllegalArgumentException("Cannot cancel another user's order");

        List<Order.OrderStatus> cancellable = List.of(
                Order.OrderStatus.PENDING, Order.OrderStatus.INVENTORY_CHECKING);
        if (!cancellable.contains(order.getStatus()))
            throw new IllegalStateException("Cannot cancel order in status: " + order.getStatus());

        order.setStatus(Order.OrderStatus.CANCELLED);
        Order saved = orderRepository.save(order);

        eventProducer.publishOrderCancelled(OrderCancelledEvent.builder()
                .eventId(UUID.randomUUID()).eventType("ORDER_CANCELLED").source("order-service")
                .timestamp(LocalDateTime.now()).orderId(orderId).userId(userId)
                .restaurantId(order.getRestaurantId())
                .reason(OrderCancelledEvent.CancelReason.USER_CANCELLED)
                .details("Cancelled by user").originalEventId(order.getEventId()).build());

        return OrderResponse.from(saved);
    }

    private Order findById(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + id));
    }
}
