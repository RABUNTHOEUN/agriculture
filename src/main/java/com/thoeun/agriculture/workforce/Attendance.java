package com.thoeun.agriculture.workforce;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.TenantId;

/** One employee's day: present, absent, half day or on leave. */
@Entity
@Table(name = "attendance")
@ApiResource("attendance")
@Getter
@Setter
@NoArgsConstructor
public class Attendance {

    public enum AttendanceStatus { PRESENT, ABSENT, HALF_DAY, LEAVE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long attendanceId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "employee_id", nullable = false)
    @JsonIgnore
    private Employee employee;

    @NotNull(message = "Date is required")
    private LocalDate workDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private AttendanceStatus status = AttendanceStatus.PRESENT;

    @DecimalMin(value = "0.0", message = "Hours worked can't be negative")
    @DecimalMax(value = "24.0", message = "Hours worked can't exceed 24")
    private BigDecimal hoursWorked;

    @DecimalMin(value = "0.0", message = "Overtime can't be negative")
    private BigDecimal overtimeHours;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @JsonProperty("employeeId")
    @NotNull(message = "employeeId is required")
    public Long getEmployeeId() {
        return employee != null ? employee.getEmployeeId() : null;
    }

    @JsonProperty("employeeId")
    public void setEmployeeId(Long id) {
        if (id == null) {
            this.employee = null;
            return;
        }
        Employee ref = new Employee();
        ref.setEmployeeId(id);
        this.employee = ref;
    }
}
