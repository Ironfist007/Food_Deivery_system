package com.fooddelivery.orderservice.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ReferenceValidationRepository {

    private final JdbcTemplate jdbcTemplate;

    public boolean userExists(Long userId) {
        return exists("users", userId);
    }

    public boolean restaurantExists(Long restaurantId) {
        return exists("restaurants", restaurantId);
    }

    public boolean addressExists(Long addressId) {
        return exists("addresses", addressId);
    }

    public boolean menuItemExists(Long menuItemId) {
        return exists("menu_items", menuItemId);
    }

    private boolean exists(String tableName, Long id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + tableName + " WHERE id = ?",
                Integer.class,
                id);
        return count != null && count > 0;
    }
}
