package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/payments")
public class PaymentController extends CrudController<Payment> {

    public PaymentController(PaymentService service) {
        super(service, "Payment");
    }
}
