package com.thoeun.agriculture.equipment;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/maintenance")
public class MaintenanceController extends CrudController<Maintenance> {

    public MaintenanceController(MaintenanceService service) {
        super(service, "Maintenance record");
    }
}
