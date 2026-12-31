package com.thoeun.agriculture.finance;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    boolean existsByNameIgnoreCase(String name);
}
