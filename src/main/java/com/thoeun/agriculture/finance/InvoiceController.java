package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/invoices")
public class InvoiceController extends CrudController<Invoice> {

    public InvoiceController(InvoiceService service) {
        super(service, "Invoice");
    }
}
