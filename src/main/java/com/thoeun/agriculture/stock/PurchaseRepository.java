package com.thoeun.agriculture.stock;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    boolean existsBySupplier(Supplier supplier);
}
