package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/workAssignments")
public class WorkAssignmentController extends CrudController<WorkAssignment> {

    public WorkAssignmentController(WorkAssignmentService service) {
        super(service, "Task");
    }
}
