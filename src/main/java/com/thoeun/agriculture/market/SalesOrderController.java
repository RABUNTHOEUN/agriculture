package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.CrudController;
import com.thoeun.agriculture.response.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequestMapping("${api.prefix}/salesOrders")
public class SalesOrderController extends CrudController<SalesOrder> {

    private final SalesOrderService orders;

    public SalesOrderController(SalesOrderService service) {
        super(service, "Order");
        this.orders = service;
    }

    /** POST /{id}/... counts as an update for permissions (salesOrders:update). */
    @PostMapping("/{id}/invoice")
    public ResponseEntity<ApiResponse> createInvoice(@PathVariable Long id) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Invoice created", orders.createInvoice(id)));
    }
}
