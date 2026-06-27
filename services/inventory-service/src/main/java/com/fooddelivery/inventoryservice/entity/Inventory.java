package com.fooddelivery.inventoryservice.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long menuItemId;

    @Column(nullable = false)
    private Long restaurantId;

    /** Total stock available */
    @Column(nullable = false)
    @Builder.Default
    private int quantity = 0;

    /** Stock reserved (for orders in-flight, not yet confirmed) */
    @Column(nullable = false)
    @Builder.Default
    private int reserved = 0;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    /** Available = quantity - reserved */
    public int getAvailable() {
        return Math.max(0, quantity - reserved);
    }

    public boolean canFulfill(int requested) {
        return getAvailable() >= requested;
    }

    public void reserve(int qty) {
        this.reserved += qty;
    }

    public void release(int qty) {
        this.reserved = Math.max(0, this.reserved - qty);
    }

    public void deduct(int qty) {
        this.quantity = Math.max(0, this.quantity - qty);
        release(qty);
    }
}
