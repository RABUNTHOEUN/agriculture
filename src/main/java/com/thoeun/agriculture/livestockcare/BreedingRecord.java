package com.thoeun.agriculture.livestockcare;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Livestock;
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

/** A mating or insemination of a female animal, through to the birth. */
@Entity
@Table(name = "breeding_record")
@ApiResource("breedingRecords")
@Getter
@Setter
@NoArgsConstructor
public class BreedingRecord {

    public enum Method { NATURAL, ARTIFICIAL_INSEMINATION }

    public enum BreedingStatus { BRED, PREGNANT, NOT_PREGNANT, BIRTHED, LOST }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long breedingRecordId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "livestock_id", nullable = false)
    @JsonIgnore
    private Livestock livestock;

    @ManyToOne
    @JoinColumn(name = "sire_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Livestock sire;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Method method = Method.NATURAL;

    @NotNull(message = "Breeding date is required")
    private LocalDate breedingDate;

    // From the species' gestation period unless given
    private LocalDate expectedDueDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private BreedingStatus status = BreedingStatus.BRED;

    private LocalDate birthDate;

    @Min(value = 0, message = "Offspring can't be negative")
    private Integer offspringCount;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @JsonProperty("livestockId")
    @NotNull(message = "livestockId is required")
    public Long getLivestockId() {
        return livestock != null ? livestock.getLivestockId() : null;
    }

    @JsonProperty("livestockId")
    public void setLivestockId(Long id) {
        if (id == null) {
            this.livestock = null;
            return;
        }
        Livestock ref = new Livestock();
        ref.setLivestockId(id);
        this.livestock = ref;
    }

    @JsonProperty("sireId")
    public Long getSireId() {
        return sire != null ? sire.getLivestockId() : null;
    }

    @JsonProperty("sireId")
    public void setSireId(Long id) {
        if (id == null) {
            this.sire = null;
            return;
        }
        Livestock ref = new Livestock();
        ref.setLivestockId(id);
        this.sire = ref;
    }
}
