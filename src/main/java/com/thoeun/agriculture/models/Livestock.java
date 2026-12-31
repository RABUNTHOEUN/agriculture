package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "livestock")
public class Livestock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long livestockId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @NotNull(message = "Animal type is required")
    private String animalType;

    @NotNull(message = "Breed is required")
    private String breed;

    @NotNull(message = "Date of birth is required")
    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    @NotNull(message = "Health status is required")
    private String healthStatus;

    // Kept at the latest vaccination by VaccinationService; optional for animals with none yet
    @PastOrPresent(message = "Vaccination date cannot be in the future")
    private LocalDate vaccinationDate;

    @OneToMany(mappedBy = "livestock", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<HealthRecords> healthRecords = new ArrayList<>();

    @OneToMany(mappedBy = "livestock", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<com.thoeun.agriculture.livestockcare.Vaccination> vaccinations = new ArrayList<>();

    // Records where this animal is the mother
    @OneToMany(mappedBy = "livestock", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<com.thoeun.agriculture.livestockcare.BreedingRecord> breedingRecords = new ArrayList<>();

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
