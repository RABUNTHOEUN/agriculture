package com.thoeun.agriculture.planting;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/cropActivities")
public class CropActivityController extends CrudController<CropActivity> {

    public CropActivityController(CropActivityService service) {
        super(service, "Crop activity");
    }
}
