package com.thoeun.agriculture.finance;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    java.util.List<Payment> findByInvoice(Invoice invoice);
}
