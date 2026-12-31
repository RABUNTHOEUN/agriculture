package com.thoeun.agriculture.repository;

import com.thoeun.agriculture.models.Inventory;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InventoryRepository extends JpaRepository<Inventory, Long> {
    boolean existsByProductName(String productName);

    boolean existsByWarehouse(com.thoeun.agriculture.stock.Warehouse warehouse);
}

