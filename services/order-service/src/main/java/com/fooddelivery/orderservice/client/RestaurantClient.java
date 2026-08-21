package com.fooddelivery.orderservice.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class RestaurantClient {

    private final RestTemplate restTemplate;

    @Value("${restaurant.service.url:http://restaurant-service:8082}")
    private String restaurantServiceUrl;

    public record MenuItemInfo(String name, BigDecimal price) {}

    @SuppressWarnings("unchecked")
    public MenuItemInfo getMenuItem(Long menuItemId) {
        try {
            String url = restaurantServiceUrl + "/api/restaurants/menu-item/" + menuItemId;
            Map<String, Object> response = restTemplate.getForObject(url, Map.class);
            if (response != null && Boolean.TRUE.equals(response.get("success"))) {
                Map<String, Object> data = (Map<String, Object>) response.get("data");
                String name  = (String) data.get("name");
                BigDecimal price = new BigDecimal(data.get("price").toString());
                return new MenuItemInfo(name, price);
            }
        } catch (Exception e) {
            log.warn("Could not fetch menu item {} from restaurant-service: {}", menuItemId, e.getMessage());
        }
        // Fallback — should not happen in production but prevents NPE
        return new MenuItemInfo("Item-" + menuItemId, BigDecimal.valueOf(100.00));
    }
}
