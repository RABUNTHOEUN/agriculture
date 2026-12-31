package com.thoeun.agriculture.planting;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Crop;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import java.time.LocalDate;

/** Work done on a crop cycle: land preparation, fertilizing, spraying, weeding, … */
@Entity
@Table(name = "crop_activity")
@ApiResource("cropActivities")
@Getter
@Setter
@NoArgsConstructor
public class CropActivity {

    public enum ActivityType { LAND_PREPARATION, SOWING, FERTILIZING, SPRAYING, WEEDING, IRRIGATION, PRUNING, SCOUTING, HARVESTING, OTHER }

    public enum ActivityStatus { PLANNED, DONE, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long cropActivityId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "crop_id", nullable = false)
    @JsonIgnore
    private Crop crop;

    @NotNull(message = "Activity type is required")
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ActivityType activityType;

    @NotNull(message = "Date is required")
    private LocalDate activityDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ActivityStatus status = ActivityStatus.DONE;

    @Size(max = 255, message = "Description must be a maximum of 255 characters")
    private String description;

    // e.g. "Urea 46%"
    @Size(max = 100, message = "Input must be a maximum of 100 characters")
    private String inputUsed;

    @DecimalMin(value = "0.0", message = "Quantity can't be negative")
    private BigDecimal quantity;

    @Size(max = 20, message = "Unit must be a maximum of 20 characters")
    private String unit;

    @DecimalMin(value = "0.0", message = "Cost can't be negative")
    private BigDecimal cost;

    @DecimalMin(value = "0.0", message = "Labor hours can't be negative")
    private BigDecimal laborHours;

    @Size(max = 100, message = "Performed by must be a maximum of 100 characters")
    private String performedBy;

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
