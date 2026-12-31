package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/budgets")
public class BudgetController extends CrudController<Budget> {

    public BudgetController(BudgetService service) {
        super(service, "Budget");
    }
}
