package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "crop")
public class Crop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long cropId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "field_id", nullable = false)
    @JsonIgnore
    private Field field;

    @NotNull(message = "Crop name is required")
    @Size(min = 3, max = 50, message = "Crop name must be between 3 and 50 characters")
    private String cropName;

    @Size(max = 50, message = "Variety must be a maximum of 50 characters")
    private String variety;

    // e.g. "Wet season 2027"
    @Size(max = 30, message = "Season must be a maximum of 30 characters")
    private String season;

    // Planned cycles can have a future planting date
    @NotNull(message = "Planting date is required")
    private LocalDate plantingDate;

    @DecimalMin(value = "0.0", inclusive = false, message = "Area planted must be a positive number")
    private BigDecimal areaPlanted;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CropStatus status = CropStatus.PLANTED;

    private LocalDate harvestDate;

    @DecimalMin(value = "0.0", inclusive = false, message = "Expected yield must be a positive number")
    private BigDecimal expectedYield;

    // Tonnes. Kept in sync with the recorded harvests when there are any (planting/HarvestService)
    @DecimalMin(value = "0.0", inclusive = false, message = "Actual yield must be a positive number")
    private BigDecimal actualYield;

    @Size(max = 500, message = "Notes must be a maximum of 500 characters")
    private String notes;

    @OneToMany(mappedBy = "crop", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<com.thoeun.agriculture.planting.CropActivity> activities = new ArrayList<>();

    @OneToMany(mappedBy = "crop", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<com.thoeun.agriculture.planting.Harvest> harvests = new ArrayList<>();

    public enum CropStatus { PLANNED, PLANTED, GROWING, HARVESTED, FAILED }

    // The parent is exposed and accepted as a plain ID, e.g. {"fieldId": 1}
    @JsonProperty("fieldId")
    @NotNull(message = "fieldId is required")
    public Long getFieldId() {
        return field != null ? field.getFieldId() : null;
    }

    @JsonProperty("fieldId")
    public void setFieldId(Long fieldId) {
        if (fieldId == null) {
            this.field = null;
            return;
        }
        Field ref = new Field();
        ref.setFieldId(fieldId);
        this.field = ref;
    }
}
