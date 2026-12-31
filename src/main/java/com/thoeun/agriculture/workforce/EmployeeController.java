package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/employees")
public class EmployeeController extends CrudController<Employee> {

    public EmployeeController(EmployeeService service) {
        super(service, "Employee");
    }
}
