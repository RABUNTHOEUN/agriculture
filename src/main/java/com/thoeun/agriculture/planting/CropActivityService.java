package com.thoeun.agriculture.planting;

import com.thoeun.agriculture.crud.CrudService;
import org.springframework.stereotype.Service;

@Service
public class CropActivityService extends CrudService<CropActivity> {

    public CropActivityService(CropActivityRepository repository) {
        super(repository, CropActivity.class, "Crop activity");
    }

    @Override
    protected void validate(CropActivity incoming, CropActivity existing) {
        if (incoming.getStatus() == null) {
            incoming.setStatus(existing != null ? existing.getStatus() : CropActivity.ActivityStatus.DONE);
        }
    }
}
