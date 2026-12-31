package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class InvoiceItemService extends CrudService<InvoiceItem> {

    private final InvoiceService invoices;

    public InvoiceItemService(InvoiceItemRepository repository, InvoiceService invoices) {
        super(repository, InvoiceItem.class, "Invoice item");
        this.invoices = invoices;
    }

    @Override
    protected void validate(InvoiceItem incoming, InvoiceItem existing) {
        if (incoming.getInvoice().getStatus() == Invoice.InvoiceStatus.CANCELLED) {
            throw new BadRequestException("This invoice is cancelled");
        }
        incoming.setLineTotal(incoming.getQuantity().multiply(incoming.getUnitPrice()));
    }

    @Override
    protected void afterCreate(InvoiceItem saved) {
        invoices.recalculate(saved.getInvoice());
    }

    @Override
    protected void afterUpdate(InvoiceItem saved, InvoiceItem previous) {
        invoices.recalculate(saved.getInvoice());
        if (!Objects.equals(previous.getInvoiceId(), saved.getInvoiceId())) {
            invoices.recalculate(previous.getInvoice());
        }
    }

    @Override
    protected void afterDelete(InvoiceItem item) {
        invoices.recalculate(item.getInvoice());
    }
}
