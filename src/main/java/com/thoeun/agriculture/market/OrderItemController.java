package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/orderItems")
public class OrderItemController extends CrudController<OrderItem> {

    public OrderItemController(OrderItemService service) {
        super(service, "Order item");
    }
}
