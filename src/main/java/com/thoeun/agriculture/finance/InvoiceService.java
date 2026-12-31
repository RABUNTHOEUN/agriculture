package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

/**
 * Invoices: numbered automatically, totals computed from the items (plus tax), and the payment
 * status (partially paid, paid) follows the payments.
 */
@Service
public class InvoiceService extends CrudService<Invoice> {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final InvoiceRepository invoices;
    private final InvoiceItemRepository items;
    private final PaymentRepository payments;
    private final RevenueLinker revenue;

    public InvoiceService(InvoiceRepository repository, InvoiceItemRepository items, PaymentRepository payments, RevenueLinker revenue) {
        super(repository, Invoice.class, "Invoice");
        this.invoices = repository;
        this.items = items;
        this.payments = payments;
        this.revenue = revenue;
    }

    @Override
    protected void validate(Invoice incoming, Invoice existing) {
        if (incoming.getInvoiceNumber() == null || incoming.getInvoiceNumber().isBlank()) {
            incoming.setInvoiceNumber(existing != null ? existing.getInvoiceNumber() : nextNumber());
        }
        boolean renumbered = existing == null || !existing.getInvoiceNumber().equalsIgnoreCase(incoming.getInvoiceNumber());
        if (renumbered && invoices.existsByInvoiceNumber(incoming.getInvoiceNumber())) {
            throw new AlreadyExistsException("Invoice " + incoming.getInvoiceNumber() + " already exists");
        }
        if (incoming.getDueDate() != null && incoming.getDueDate().isBefore(incoming.getIssueDate())) {
            throw new BadRequestException("The due date can't be before the issue date");
        }
        Invoice.InvoiceStatus status = incoming.getStatus() == null ? Invoice.InvoiceStatus.DRAFT : incoming.getStatus();
        if (existing != null && (status == Invoice.InvoiceStatus.PAID || status == Invoice.InvoiceStatus.PARTIALLY_PAID)) {
            // Set by payments, not by hand
            status = existing.getStatus();
        }
        if (status == Invoice.InvoiceStatus.CANCELLED && existing != null && existing.getAmountPaid().signum() > 0) {
            throw new BadRequestException("This invoice has payments; remove them before cancelling it");
        }
        incoming.setStatus(status == Invoice.InvoiceStatus.PAID || status == Invoice.InvoiceStatus.PARTIALLY_PAID ? Invoice.InvoiceStatus.DRAFT : status);
    }

    @Override
    protected void afterCreate(Invoice saved) {
        recalculate(saved);
    }

    @Override
    protected void afterUpdate(Invoice saved, Invoice previous) {
        recalculate(saved);
    }

    @Override
    protected void beforeDelete(Invoice invoice) {
        payments.findByInvoice(invoice).forEach(p -> revenue.remove(p.getRevenueId()));
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("subtotal", "taxAmount", "total", "amountPaid", "balanceDue");
    }

    /** Recomputes the totals and the payment status. Called after items or payments change. */
    public void recalculate(Invoice invoice) {
        BigDecimal subtotal = items.findByInvoice(invoice).stream().map(InvoiceItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal rate = invoice.getTaxRate() == null ? BigDecimal.ZERO : invoice.getTaxRate();
        BigDecimal tax = subtotal.multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(tax);
        BigDecimal paid = payments.findByInvoice(invoice).stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        invoice.setSubtotal(subtotal);
        invoice.setTaxAmount(tax);
        invoice.setTotal(total);
        invoice.setAmountPaid(paid);
        invoice.setBalanceDue(total.subtract(paid));
        if (invoice.getStatus() != Invoice.InvoiceStatus.CANCELLED) {
            if (paid.signum() > 0 && paid.compareTo(total) >= 0) {
                invoice.setStatus(Invoice.InvoiceStatus.PAID);
            } else if (paid.signum() > 0) {
                invoice.setStatus(Invoice.InvoiceStatus.PARTIALLY_PAID);
            } else if (invoice.getStatus() == Invoice.InvoiceStatus.PAID || invoice.getStatus() == Invoice.InvoiceStatus.PARTIALLY_PAID) {
                invoice.setStatus(Invoice.InvoiceStatus.SENT);
            }
        }
        invoices.save(invoice);
    }

    private String nextNumber() {
        long n = invoices.count() + 1;
        String number;
        do {
            number = String.format("INV-%04d", n++);
        } while (invoices.existsByInvoiceNumber(number));
        return number;
    }
}
