package com.thoeun.agriculture.workforce;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    boolean existsByEmployeeAndWorkDate(Employee employee, LocalDate workDate);

    java.util.List<Attendance> findByEmployeeAndWorkDateBetween(Employee employee, LocalDate from, LocalDate to);
}
