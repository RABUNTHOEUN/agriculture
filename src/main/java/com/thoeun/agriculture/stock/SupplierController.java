package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/suppliers")
public class SupplierController extends CrudController<Supplier> {

    public SupplierController(SupplierService service) {
        super(service, "Supplier");
    }
}
