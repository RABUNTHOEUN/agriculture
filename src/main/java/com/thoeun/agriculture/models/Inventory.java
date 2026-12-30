package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "inventory")
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long inventoryId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @NotNull(message = "Product name is required")
    @Size(min = 3, max = 100, message = "Product name must be between 3 and 100 characters")
    private String productName;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be greater than zero")
    private BigDecimal quantity;

    @NotNull(message = "Available from date is required")
    @PastOrPresent(message = "Available from date cannot be in the future")
    private LocalDate availableFrom;

    @NotNull(message = "Price per unit is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Price per unit must be greater than zero")
    private BigDecimal pricePerUnit;

    // Getters and Setters

    // The parent is exposed and accepted as a plain ID, e.g. {"farmId": 1}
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
