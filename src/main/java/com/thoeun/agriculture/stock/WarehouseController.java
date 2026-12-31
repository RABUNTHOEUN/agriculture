package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/warehouses")
public class WarehouseController extends CrudController<Warehouse> {

    public WarehouseController(WarehouseService service) {
        super(service, "Warehouse");
    }
}
