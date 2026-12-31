package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.models.Inventory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PurchaseItemRepository extends JpaRepository<PurchaseItem, Long> {

    List<PurchaseItem> findByPurchase(Purchase purchase);

    boolean existsByInventory(Inventory inventory);
}
