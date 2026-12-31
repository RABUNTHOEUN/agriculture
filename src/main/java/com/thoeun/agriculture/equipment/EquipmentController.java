package com.thoeun.agriculture.equipment;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/equipment")
public class EquipmentController extends CrudController<Equipment> {

    public EquipmentController(EquipmentService service) {
        super(service, "Equipment");
    }
}
