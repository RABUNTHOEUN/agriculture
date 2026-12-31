package com.thoeun.agriculture.equipment;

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

/** A service, repair or inspection of a machine. Its cost is recorded as an expense. */
@Entity
@Table(name = "maintenance_record")
@ApiResource("maintenance")
@Getter
@Setter
@NoArgsConstructor
public class Maintenance {

    public enum MaintenanceType { SERVICE, REPAIR, INSPECTION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long maintenanceId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "equipment_id", nullable = false)
    @JsonIgnore
    private Equipment equipment;

    @NotNull(message = "Date is required")
    @PastOrPresent(message = "Date cannot be in the future")
    private LocalDate maintenanceDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private MaintenanceType maintenanceType = MaintenanceType.SERVICE;

    @Size(max = 255, message = "Description must be a maximum of 255 characters")
    private String description;

    @DecimalMin(value = "0.0", message = "Cost can't be negative")
    private BigDecimal cost;

    @Size(max = 100, message = "Performed by must be a maximum of 100 characters")
    private String performedBy;

    @DecimalMin(value = "0.0", message = "Meter reading can't be negative")
    private BigDecimal meterReading;

    private LocalDate nextDueDate;

    // The expense recorded for the cost (server-managed)
    private Long expenseId;

    @JsonProperty("equipmentId")
    @NotNull(message = "equipmentId is required")
    public Long getEquipmentId() {
        return equipment != null ? equipment.getEquipmentId() : null;
    }

    @JsonProperty("equipmentId")
    public void setEquipmentId(Long id) {
        if (id == null) {
            this.equipment = null;
            return;
        }
        Equipment ref = new Equipment();
        ref.setEquipmentId(id);
        this.equipment = ref;
    }
}
