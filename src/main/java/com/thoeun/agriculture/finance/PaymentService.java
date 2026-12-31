package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Set;

/** Payments settle invoices (never more than the balance) and are booked as revenue on the invoice's farm. */
@Service
public class PaymentService extends CrudService<Payment> {

    private final PaymentRepository payments;
    private final InvoiceService invoices;
    private final RevenueLinker revenue;

    public PaymentService(PaymentRepository repository, InvoiceService invoices, RevenueLinker revenue) {
        super(repository, Payment.class, "Payment");
        this.payments = repository;
        this.invoices = invoices;
        this.revenue = revenue;
    }

    @Override
    protected void validate(Payment incoming, Payment existing) {
        Invoice invoice = incoming.getInvoice();
        if (invoice.getStatus() == Invoice.InvoiceStatus.CANCELLED) {
            throw new BadRequestException("This invoice is cancelled");
        }
        if (invoice.getTotal().signum() == 0) {
            throw new BadRequestException("Add items to the invoice before recording payments");
        }
        BigDecimal balance = invoice.getBalanceDue();
        if (existing != null && Objects.equals(existing.getInvoiceId(), incoming.getInvoiceId())) {
            balance = balance.add(existing.getAmount());
        }
        if (incoming.getAmount().compareTo(balance) > 0) {
            throw new BadRequestException("The payment is more than the balance due (" + balance.stripTrailingZeros().toPlainString() + ")");
        }
        if (incoming.getMethod() == null) {
            incoming.setMethod(Payment.PaymentMethod.CASH);
        }
    }

    @Override
    protected void afterCreate(Payment saved) {
        book(saved);
        invoices.recalculate(saved.getInvoice());
    }

    @Override
    protected void afterUpdate(Payment saved, Payment previous) {
        book(saved);
        invoices.recalculate(saved.getInvoice());
        if (!Objects.equals(previous.getInvoiceId(), saved.getInvoiceId())) {
            invoices.recalculate(previous.getInvoice());
        }
    }

    @Override
    protected void beforeDelete(Payment payment) {
        revenue.remove(payment.getRevenueId());
    }

    @Override
    protected void afterDelete(Payment payment) {
        invoices.recalculate(payment.getInvoice());
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("revenueId");
    }

    private void book(Payment payment) {
        Invoice invoice = payment.getInvoice();
        payment.setRevenueId(revenue.sync(payment.getRevenueId(), invoice.getFarm(), payment.getAmount(), payment.getPaymentDate(),
                "Invoice " + invoice.getInvoiceNumber() + " payment"));
        payments.save(payment);
    }
}
