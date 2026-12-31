package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/attendance")
public class AttendanceController extends CrudController<Attendance> {

    public AttendanceController(AttendanceService service) {
        super(service, "Attendance");
    }
}
