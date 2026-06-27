package com.fooddelivery.inventoryservice.controller;

import com.fooddelivery.common.dto.ApiResponse;
import com.fooddelivery.inventoryservice.entity.Inventory;
import com.fooddelivery.inventoryservice.repository.InventoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryRepository inventoryRepository;

    @GetMapping("/restaurant/{restaurantId}")
    public ResponseEntity<ApiResponse<List<Inventory>>> getByRestaurant(@PathVariable Long restaurantId) {
        return ResponseEntity.ok(ApiResponse.success(inventoryRepository.findByRestaurantId(restaurantId)));
    }

    @GetMapping("/item/{menuItemId}")
    public ResponseEntity<ApiResponse<Inventory>> getByItem(@PathVariable Long menuItemId) {
        return inventoryRepository.findByMenuItemId(menuItemId)
                .map(inv -> ResponseEntity.ok(ApiResponse.success(inv)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/item/{menuItemId}/restock")
    public ResponseEntity<ApiResponse<Inventory>> restock(
            @PathVariable Long menuItemId,
            @RequestParam int quantity) {
        return inventoryRepository.findByMenuItemId(menuItemId).map(inv -> {
            inv.setQuantity(inv.getQuantity() + quantity);
            Inventory saved = inventoryRepository.save(inv);
            return ResponseEntity.ok(ApiResponse.success("Restocked", saved));
        }).orElse(ResponseEntity.notFound().build());
    }
}
