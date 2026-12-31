package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/payrolls")
public class PayrollController extends CrudController<Payroll> {

    public PayrollController(PayrollService service) {
        super(service, "Payroll");
    }
}
