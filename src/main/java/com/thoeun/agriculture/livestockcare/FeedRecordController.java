package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/feedRecords")
public class FeedRecordController extends CrudController<FeedRecord> {

    public FeedRecordController(FeedRecordService service) {
        super(service, "Feed record");
    }
}
