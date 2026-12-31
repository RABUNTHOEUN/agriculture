package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/invoiceItems")
public class InvoiceItemController extends CrudController<InvoiceItem> {

    public InvoiceItemController(InvoiceItemService service) {
        super(service, "Invoice item");
    }
}
