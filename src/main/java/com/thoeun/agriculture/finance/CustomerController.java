package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/customers")
public class CustomerController extends CrudController<Customer> {

    public CustomerController(CustomerService service) {
        super(service, "Customer");
    }
}
