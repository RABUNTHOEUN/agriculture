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

/** Pay for one employee and period, worked out from attendance. Paying it records an expense. */
@Entity
@Table(name = "payroll")
@ApiResource("payrolls")
@Getter
@Setter
@NoArgsConstructor
public class Payroll {

    public enum PayrollStatus { DRAFT, PAID }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long payrollId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "employee_id", nullable = false)
    @JsonIgnore
    private Employee employee;

    @NotNull(message = "Period start is required")
    private LocalDate periodStart;

    @NotNull(message = "Period end is required")
    private LocalDate periodEnd;

    // Computed from attendance
    private BigDecimal daysWorked;

    private BigDecimal hoursWorked;

    private BigDecimal grossPay;

    @DecimalMin(value = "0.0", message = "Bonus can't be negative")
    private BigDecimal bonus;

    @DecimalMin(value = "0.0", message = "Deductions can't be negative")
    private BigDecimal deductions;

    private BigDecimal netPay;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PayrollStatus status = PayrollStatus.DRAFT;

    private LocalDate paidDate;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    // The expense recorded when paid (server-managed)
    private Long expenseId;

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
