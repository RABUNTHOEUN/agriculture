package com.thoeun.agriculture.workforce;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Field;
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

/** A task for the farm, optionally given to an employee and tied to a field. */
@Entity
@Table(name = "work_assignment")
@ApiResource("workAssignments")
@Getter
@Setter
@NoArgsConstructor
public class WorkAssignment {

    public enum Priority { LOW, MEDIUM, HIGH }

    public enum TaskStatus { TODO, IN_PROGRESS, DONE, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long workAssignmentId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @ManyToOne
    @JoinColumn(name = "employee_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Employee employee;

    @ManyToOne
    @JoinColumn(name = "field_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Field field;

    @NotNull(message = "Title is required")
    @Size(min = 3, max = 100, message = "Title must be between 3 and 100 characters")
    private String title;

    @Size(max = 500, message = "Description must be a maximum of 500 characters")
    private String description;

    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Priority priority = Priority.MEDIUM;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private TaskStatus status = TaskStatus.TODO;

    // Set by the server when the task is done
    private LocalDate completedDate;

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

    @JsonProperty("employeeId")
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

    @JsonProperty("fieldId")
    public Long getFieldId() {
        return field != null ? field.getFieldId() : null;
    }

    @JsonProperty("fieldId")
    public void setFieldId(Long id) {
        if (id == null) {
            this.field = null;
            return;
        }
        Field ref = new Field();
        ref.setFieldId(id);
        this.field = ref;
    }
}
