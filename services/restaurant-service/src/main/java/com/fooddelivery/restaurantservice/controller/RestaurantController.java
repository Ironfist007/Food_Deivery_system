package com.fooddelivery.restaurantservice.controller;

import com.fooddelivery.common.dto.ApiResponse;
import com.fooddelivery.restaurantservice.entity.MenuItem;
import com.fooddelivery.restaurantservice.entity.Restaurant;
import com.fooddelivery.restaurantservice.repository.MenuItemRepository;
import com.fooddelivery.restaurantservice.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/restaurants")
@RequiredArgsConstructor
public class RestaurantController {

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Restaurant>>> getAll(
            @RequestParam(name = "city", required = false) String city,
            @RequestParam(name = "cuisine", required = false) String cuisine) {

        List<Restaurant> results;
        if (city != null) {
            results = restaurantRepository.findByCityIgnoreCaseAndActiveTrue(city);
        } else if (cuisine != null) {
            results = restaurantRepository.findByCuisineTypeIgnoreCaseAndActiveTrue(cuisine);
        } else {
            results = restaurantRepository.findByActiveTrue();
        }
        return ResponseEntity.ok(ApiResponse.success(results));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<Restaurant>> getById(@PathVariable("id") Long id) {
        return restaurantRepository.findById(id)
                .map(r -> ResponseEntity.ok(ApiResponse.success(r)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/menu")
    public ResponseEntity<ApiResponse<List<MenuItem>>> getMenu(@PathVariable("id") Long id) {
        return ResponseEntity.ok(ApiResponse.success(
                menuItemRepository.findByRestaurantIdAndAvailableTrue(id)));
    }

    @GetMapping("/menu-item/{menuItemId}")
    public ResponseEntity<ApiResponse<MenuItem>> getMenuItem(@PathVariable("menuItemId") Long menuItemId) {
        return menuItemRepository.findById(menuItemId)
                .map(m -> ResponseEntity.ok(ApiResponse.success(m)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Restaurant>> create(@RequestBody Restaurant restaurant) {
        Restaurant saved = restaurantRepository.save(restaurant);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(saved));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<Restaurant>> update(
            @PathVariable("id") Long id, @RequestBody Restaurant updates) {
        return restaurantRepository.findById(id).map(r -> {
            if (updates.getName() != null)        r.setName(updates.getName());
            if (updates.getDescription() != null) r.setDescription(updates.getDescription());
            if (updates.getCuisineType() != null) r.setCuisineType(updates.getCuisineType());
            return ResponseEntity.ok(ApiResponse.success(restaurantRepository.save(r)));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{restaurantId}/menu")
    public ResponseEntity<ApiResponse<MenuItem>> addMenuItem(
            @PathVariable("restaurantId") Long restaurantId,
            @RequestBody MenuItem item) {
        item.setRestaurantId(restaurantId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(menuItemRepository.save(item)));
    }
}
