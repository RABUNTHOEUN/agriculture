package com.thoeun.agriculture.planting;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Crop;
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
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One picking/cutting of a crop cycle. Quantities are in kilograms. */
@Entity
@Table(name = "harvest")
@ApiResource("harvests")
@Getter
@Setter
@NoArgsConstructor
public class Harvest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long harvestId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "crop_id", nullable = false)
    @JsonIgnore
    private Crop crop;

    @NotNull(message = "Harvest date is required")
    @PastOrPresent(message = "Harvest date cannot be in the future")
    private LocalDate harvestDate;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be a positive number")
    private BigDecimal quantity;

    // e.g. "A", "Grade 1", "Export"
    @Size(max = 20, message = "Quality grade must be a maximum of 20 characters")
    private String qualityGrade;

    @Size(max = 100, message = "Storage location must be a maximum of 100 characters")
    private String storageLocation;

    // The last harvest of the cycle: marks the crop as harvested
    private boolean finalHarvest;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @JsonProperty("cropId")
    @NotNull(message = "cropId is required")
    public Long getCropId() {
        return crop != null ? crop.getCropId() : null;
    }

    @JsonProperty("cropId")
    public void setCropId(Long cropId) {
        if (cropId == null) {
            this.crop = null;
            return;
        }
        Crop ref = new Crop();
        ref.setCropId(cropId);
        this.crop = ref;
    }
}
