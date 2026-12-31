package com.thoeun.agriculture.finance;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, Long> {

    java.util.List<InvoiceItem> findByInvoice(Invoice invoice);
}
