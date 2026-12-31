package com.thoeun.agriculture.compliance;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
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

/** A legal, buyer or certification requirement and whether the farm meets it. */
@Entity
@Table(name = "compliance_item")
@ApiResource("complianceItems")
@Getter
@Setter
@NoArgsConstructor
public class ComplianceItem {

    public enum ComplianceCategory { PESTICIDE_USE, WATER, LABOUR, FOOD_SAFETY, ANIMAL_WELFARE, ENVIRONMENT, CERTIFICATION, TAX, OTHER }

    public enum ComplianceStatus { PENDING, COMPLIANT, NON_COMPLIANT, NOT_APPLICABLE }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long complianceItemId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @NotNull(message = "Requirement is required")
    @Size(min = 3, max = 150, message = "Requirement must be between 3 and 150 characters")
    private String requirement;

    @Size(max = 100, message = "Authority must be a maximum of 100 characters")
    private String authority;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ComplianceCategory category = ComplianceCategory.OTHER;

    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ComplianceStatus status = ComplianceStatus.PENDING;

    private LocalDate lastReviewed;

    @Size(max = 100, message = "Responsible must be a maximum of 100 characters")
    private String responsible;

    @Size(max = 500, message = "Notes must be a maximum of 500 characters")
    private String notes;

    @JsonProperty("farmId")
    @NotNull(message = "farmId is required")
    public Long getFarmId() {
        return farm != null ? farm.getFarmId() : null;
    }

    @JsonProperty("farmId")
    public void setFarmId(Long id) {
        if (id == null) {
            this.farm = null;
            return;
        }
        Farm ref = new Farm();
        ref.setFarmId(id);
        this.farm = ref;
    }
}
