package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "field")
public class Field {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long fieldId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @NotNull(message = "Field name is required")
    @Size(min = 3, max = 50, message = "Field name must be between 3 and 50 characters")
    private String fieldName;

    @DecimalMin(value = "0.0", inclusive = false, message = "Size must be a positive number")
    private BigDecimal size; // Size in acres or hectares

    @Size(max = 50, message = "Crop type must be a maximum of 50 characters")
    private String cropType;

    // Centre of the boundary, for markers (WGS 84)
    @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
    private Double latitude;

    @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
    private Double longitude;

    // Boundary polygon as JSON [[lat, lng], …]; drawn on the farm map
    @Size(max = 20000, message = "Boundary is too detailed")
    @Column(columnDefinition = "TEXT")
    private String boundary;

    @OneToMany(mappedBy = "field", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Crop> crops = new ArrayList<>();

    @OneToMany(mappedBy = "field", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Soil> soilTests = new ArrayList<>();

    @OneToMany(mappedBy = "field", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Irrigation> irrigations = new ArrayList<>();

    // Additional Getters and Setters if needed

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
