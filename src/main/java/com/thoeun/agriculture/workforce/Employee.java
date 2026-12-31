package com.thoeun.agriculture.workforce;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.TenantId;

/** Someone who works on a farm, and how they're paid. */
@Entity
@Table(name = "employee")
@ApiResource("employees")
@Getter
@Setter
@NoArgsConstructor
public class Employee {

    public enum EmploymentType { FULL_TIME, PART_TIME, SEASONAL, CONTRACT }

    public enum PayType { DAILY, HOURLY, MONTHLY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long employeeId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @NotNull(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String fullName;

    @Size(max = 60, message = "Position must be a maximum of 60 characters")
    private String position;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EmploymentType employmentType = EmploymentType.FULL_TIME;

    @Size(max = 30, message = "Phone must be a maximum of 30 characters")
    private String phone;

    private LocalDate hireDate;

    // How payRate is applied by payroll
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PayType payType = PayType.DAILY;

    @NotNull(message = "Pay rate is required")
    @DecimalMin(value = "0.0", message = "Pay rate can't be negative")
    private BigDecimal payRate;

    private boolean active = true;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Attendance> attendance = new ArrayList<>();

    @OneToMany(mappedBy = "employee", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Payroll> payrolls = new ArrayList<>();

    @JsonProperty("farmId")
    @NotNull(message = "farmId is required")
    public Long getFarmId() {
        return farm != null ? farm.getFarmId() : null;
    }

    @JsonProperty("farmId")
    public void setFarmId(Long id) {
        if (id == null) {
            this.farm = null;
            return;
        }
        Farm ref = new Farm();
        ref.setFarmId(id);
        this.farm = ref;
    }
}
