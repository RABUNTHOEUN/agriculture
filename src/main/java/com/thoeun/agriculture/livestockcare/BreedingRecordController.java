package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/breedingRecords")
public class BreedingRecordController extends CrudController<BreedingRecord> {

    public BreedingRecordController(BreedingRecordService service) {
        super(service, "Breeding record");
    }
}
