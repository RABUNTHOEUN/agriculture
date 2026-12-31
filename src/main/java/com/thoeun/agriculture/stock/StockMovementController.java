package com.thoeun.agriculture.stock;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/stockMovements")
public class StockMovementController extends CrudController<StockMovement> {

    public StockMovementController(StockMovementService service) {
        super(service, "Stock movement");
    }
}
