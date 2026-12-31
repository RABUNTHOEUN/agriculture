package com.thoeun.agriculture.compliance;

import com.thoeun.agriculture.crud.CrudService;
import org.springframework.stereotype.Service;

@Service
public class ComplianceItemService extends CrudService<ComplianceItem> {

    public ComplianceItemService(ComplianceItemRepository repository) {
        super(repository, ComplianceItem.class, "Compliance item");
    }
}
