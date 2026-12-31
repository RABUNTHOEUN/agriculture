package com.thoeun.agriculture.market;

import com.thoeun.agriculture.finance.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalesOrderRepository extends JpaRepository<SalesOrder, Long> {

    boolean existsByOrderNumber(String orderNumber);

    boolean existsByCustomer(Customer customer);
}
