package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudController;
import com.thoeun.agriculture.models.Inventory;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/inventories")
public class InventoryController extends CrudController<Inventory> {

    public InventoryController(InventoryService service) {
        super(service, "Inventory item");
    }
}
