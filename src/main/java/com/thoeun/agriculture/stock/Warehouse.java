package com.thoeun.agriculture.stock;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;

/** A store, shed or silo on a farm. */
@Entity
@Table(name = "warehouse")
@ApiResource("warehouses")
@Getter
@Setter
@NoArgsConstructor
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long warehouseId;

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

    @Size(max = 150, message = "Location must be a maximum of 150 characters")
    private String location;

    // Square metres
    @DecimalMin(value = "0.0", inclusive = false, message = "Capacity must be a positive number")
    private BigDecimal capacity;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @JsonProperty("farmId")
    @NotNull(message = "farmId is required")
    public Long getFarmId() {
        return farm != null ? farm.getFarmId() : null;
    }

    @JsonProperty("farmId")
    public void setFarmId(Long farmId) {
        if (farmId == null) {
            this.farm = null;
            return;
        }
        Farm ref = new Farm();
        ref.setFarmId(farmId);
        this.farm = ref;
    }
}
