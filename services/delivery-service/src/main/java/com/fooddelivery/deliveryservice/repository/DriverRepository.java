package com.fooddelivery.deliveryservice.repository;

import com.fooddelivery.deliveryservice.entity.Driver;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DriverRepository extends JpaRepository<Driver, Long> {
    List<Driver> findByAvailableTrue();
    Optional<Driver> findFirstByAvailableTrue();
}
