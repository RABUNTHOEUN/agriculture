package com.thoeun.agriculture.workforce;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import org.springframework.stereotype.Service;

import java.util.Objects;

/** One attendance entry per employee per day. */
@Service
public class AttendanceService extends CrudService<Attendance> {

    private final AttendanceRepository attendance;

    public AttendanceService(AttendanceRepository repository) {
        super(repository, Attendance.class, "Attendance");
        this.attendance = repository;
    }

    @Override
    protected void validate(Attendance incoming, Attendance existing) {
        boolean moved = existing == null || !Objects.equals(existing.getEmployeeId(), incoming.getEmployeeId())
                || !existing.getWorkDate().equals(incoming.getWorkDate());
        if (moved && attendance.existsByEmployeeAndWorkDate(incoming.getEmployee(), incoming.getWorkDate())) {
            throw new AlreadyExistsException(incoming.getEmployee().getFullName() + " already has attendance for " + incoming.getWorkDate());
        }
        if (incoming.getStatus() == null) {
            incoming.setStatus(Attendance.AttendanceStatus.PRESENT);
        }
    }
}
