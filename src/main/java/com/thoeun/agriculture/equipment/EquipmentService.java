package com.thoeun.agriculture.equipment;

import com.thoeun.agriculture.crud.CrudService;
import org.springframework.stereotype.Service;

@Service
public class EquipmentService extends CrudService<Equipment> {

    public EquipmentService(EquipmentRepository repository) {
        super(repository, Equipment.class, "Equipment");
    }
}
