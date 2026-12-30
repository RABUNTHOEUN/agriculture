package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "health_records")
public class HealthRecords {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long healthRecordId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "livestock_id", nullable = false)
    @JsonIgnore
    private Livestock livestock;

    @NotNull(message = "Checkup date is required")
    @PastOrPresent(message = "Checkup date cannot be in the future")
    private LocalDate checkupDate;

    @NotNull(message = "Diagnosis is required")
    @Size(min = 3, max = 200, message = "Diagnosis must be between 3 and 200 characters")
    private String diagnosis;

    @NotNull(message = "Treatment is required")
    @Size(min = 3, max = 200, message = "Treatment must be between 3 and 200 characters")
    private String treatment;

    //    @PastOrPresent(message = "Next checkup date cannot be in the future")
    @NotNull(message = "Next checkup date is required")
    private LocalDate nextCheckupDate;

    // Additional Getters and Setters if needed

    // The parent is exposed and accepted as a plain ID, e.g. {"livestockId": 1}
    @JsonProperty("livestockId")
    @NotNull(message = "livestockId is required")
    public Long getLivestockId() {
        return livestock != null ? livestock.getLivestockId() : null;
    }

    @JsonProperty("livestockId")
    public void setLivestockId(Long livestockId) {
        if (livestockId == null) {
            this.livestock = null;
            return;
        }
        Livestock ref = new Livestock();
        ref.setLivestockId(livestockId);
        this.livestock = ref;
    }
}
