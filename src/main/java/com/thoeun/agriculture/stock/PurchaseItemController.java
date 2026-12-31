package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/purchaseItems")
public class PurchaseItemController extends CrudController<PurchaseItem> {

    public PurchaseItemController(PurchaseItemService service) {
        super(service, "Purchase item");
    }
}
