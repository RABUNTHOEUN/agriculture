package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudService;
import org.springframework.stereotype.Service;

@Service
public class EmployeeService extends CrudService<Employee> {

    public EmployeeService(EmployeeRepository repository) {
        super(repository, Employee.class, "Employee");
    }
}
