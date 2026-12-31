package com.thoeun.agriculture.compliance;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/complianceItems")
public class ComplianceItemController extends CrudController<ComplianceItem> {

    public ComplianceItemController(ComplianceItemService service) {
        super(service, "Compliance item");
    }
}
