package com.fooddelivery.orderservice.service;

import com.fooddelivery.common.events.*;
import com.fooddelivery.orderservice.dto.OrderDto.*;
import com.fooddelivery.orderservice.entity.Order;
import com.fooddelivery.orderservice.entity.OrderItem;
import com.fooddelivery.orderservice.exception.OrderNotFoundException;
import com.fooddelivery.orderservice.kafka.producer.OrderEventProducer;
import com.fooddelivery.orderservice.repository.OrderRepository;
import com.fooddelivery.orderservice.repository.ReferenceValidationRepository;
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
    private final ReferenceValidationRepository referenceValidationRepository;
    private final OrderEventProducer eventProducer;

    @Transactional
    public OrderResponse createOrder(Long userId, CreateOrderRequest request) {
        validateReferences(userId, request);

        UUID eventId = UUID.randomUUID();

        // Build order items with prices fetched from request
        // (In production, validate prices against restaurant-service via REST)
        List<OrderItem> items = request.getItems().stream().map(itemReq -> {
            // Price placeholder: real impl calls restaurant-service
            BigDecimal unitPrice = BigDecimal.valueOf(100.00); // TODO: fetch from restaurant-service
            return OrderItem.builder()
                    .menuItemId(itemReq.getMenuItemId())
                    .foodName("Item-" + itemReq.getMenuItemId()) // TODO: fetch name
                    .quantity(itemReq.getQuantity())
                    .unitPrice(unitPrice)
                    .subtotal(unitPrice.multiply(BigDecimal.valueOf(itemReq.getQuantity())))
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

        // Link items to order
        items.forEach(item -> item.setOrder(order));
        order.getOrderItems().addAll(items);

        Order saved = orderRepository.save(order);
        log.info("Order created id={} userId={}", saved.getId(), userId);

        // Publish to Kafka — triggers the event-driven chain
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

        // Update status to show inventory check is in progress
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

        if (!order.getUserId().equals(userId)) {
            throw new IllegalArgumentException("Cannot cancel another user's order");
        }

        List<Order.OrderStatus> cancellableStatuses = List.of(
                Order.OrderStatus.PENDING, Order.OrderStatus.INVENTORY_CHECKING);

        if (!cancellableStatuses.contains(order.getStatus())) {
            throw new IllegalStateException("Order cannot be cancelled in status: " + order.getStatus());
        }

        order.setStatus(Order.OrderStatus.CANCELLED);
        Order saved = orderRepository.save(order);

        OrderCancelledEvent event = OrderCancelledEvent.builder()
                .eventId(UUID.randomUUID())
                .eventType("ORDER_CANCELLED")
                .source("order-service")
                .timestamp(LocalDateTime.now())
                .orderId(orderId)
                .userId(userId)
                .restaurantId(order.getRestaurantId())
                .reason(OrderCancelledEvent.CancelReason.USER_CANCELLED)
                .details("Cancelled by user")
                .originalEventId(order.getEventId())
                .build();

        eventProducer.publishOrderCancelled(event);
        return OrderResponse.from(saved);
    }

    private Order findById(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException("Order not found: " + id));
    }

    private void validateReferences(Long userId, CreateOrderRequest request) {
        if (!referenceValidationRepository.userExists(userId)) {
            throw new IllegalArgumentException("User not found: " + userId);
        }
        if (!referenceValidationRepository.restaurantExists(request.getRestaurantId())) {
            throw new IllegalArgumentException("Restaurant not found: " + request.getRestaurantId());
        }
        if (request.getDeliveryAddressId() != null
                && !referenceValidationRepository.addressExists(request.getDeliveryAddressId())) {
            throw new IllegalArgumentException("Delivery address not found: " + request.getDeliveryAddressId());
        }

        request.getItems().forEach(item -> {
            if (!referenceValidationRepository.menuItemExists(item.getMenuItemId())) {
                throw new IllegalArgumentException("Menu item not found: " + item.getMenuItemId());
            }
        });
    }
}
