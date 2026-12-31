package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/productionRecords")
public class ProductionRecordController extends CrudController<ProductionRecord> {

    public ProductionRecordController(ProductionRecordService service) {
        super(service, "Production record");
    }
}
