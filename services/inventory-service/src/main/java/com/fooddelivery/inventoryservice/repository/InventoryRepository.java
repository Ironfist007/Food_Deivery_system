package com.fooddelivery.inventoryservice.repository;

import com.fooddelivery.inventoryservice.entity.Inventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryRepository extends JpaRepository<Inventory, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Inventory i WHERE i.menuItemId = :menuItemId")
    Optional<Inventory> findByMenuItemIdForUpdate(Long menuItemId);

    List<Inventory> findByRestaurantId(Long restaurantId);

    Optional<Inventory> findByMenuItemId(Long menuItemId);
}
