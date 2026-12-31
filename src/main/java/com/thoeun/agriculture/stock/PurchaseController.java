package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/purchases")
public class PurchaseController extends CrudController<Purchase> {

    public PurchaseController(PurchaseService service) {
        super(service, "Purchase");
    }
}
