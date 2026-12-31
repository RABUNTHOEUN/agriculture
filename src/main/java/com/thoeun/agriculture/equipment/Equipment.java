package com.thoeun.agriculture.equipment;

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

/** Tractors, pumps, sprayers and other machinery. */
@Entity
@Table(name = "equipment")
@ApiResource("equipment")
@Getter
@Setter
@NoArgsConstructor
public class Equipment {

    public enum EquipmentType { TRACTOR, HARVESTER, PUMP, SPRAYER, VEHICLE, IRRIGATION, TOOL, OTHER }

    public enum EquipmentStatus { AVAILABLE, IN_USE, UNDER_MAINTENANCE, RETIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long equipmentId;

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
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EquipmentType equipmentType = EquipmentType.OTHER;

    @Size(max = 100, message = "Make and model must be a maximum of 100 characters")
    private String makeModel;

    @Size(max = 50, message = "Serial number must be a maximum of 50 characters")
    private String serialNumber;

    private LocalDate purchaseDate;

    @DecimalMin(value = "0.0", message = "Purchase cost can't be negative")
    private BigDecimal purchaseCost;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EquipmentStatus status = EquipmentStatus.AVAILABLE;

    // Hour meter; raised by maintenance readings
    @DecimalMin(value = "0.0", message = "Hours used can't be negative")
    private BigDecimal hoursUsed;

    private LocalDate nextServiceDate;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @OneToMany(mappedBy = "equipment", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Maintenance> maintenance = new ArrayList<>();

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
