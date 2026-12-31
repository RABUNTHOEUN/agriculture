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

/** A vaccine given to an animal, and when the next dose is due. */
@Entity
@Table(name = "vaccination")
@ApiResource("vaccinations")
@Getter
@Setter
@NoArgsConstructor
public class Vaccination {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long vaccinationId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "livestock_id", nullable = false)
    @JsonIgnore
    private Livestock livestock;

    @NotNull(message = "Vaccine is required")
    @Size(min = 2, max = 100, message = "Vaccine must be between 2 and 100 characters")
    private String vaccine;

    @NotNull(message = "Date is required")
    @PastOrPresent(message = "Date cannot be in the future")
    private LocalDate vaccinationDate;

    @Size(max = 50, message = "Dose must be a maximum of 50 characters")
    private String dose;

    @Size(max = 100, message = "Given by must be a maximum of 100 characters")
    private String administeredBy;

    private LocalDate nextDueDate;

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
}
