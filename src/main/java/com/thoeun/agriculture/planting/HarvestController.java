package com.thoeun.agriculture.planting;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/harvests")
public class HarvestController extends CrudController<Harvest> {

    public HarvestController(HarvestService service) {
        super(service, "Harvest");
    }
}
