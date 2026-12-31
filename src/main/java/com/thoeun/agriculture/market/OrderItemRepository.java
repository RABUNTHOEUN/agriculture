package com.thoeun.agriculture.market;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    java.util.List<OrderItem> findBySalesOrder(SalesOrder salesOrder);

    boolean existsByProduct(Product product);
}
