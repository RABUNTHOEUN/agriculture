package com.thoeun.agriculture.stock;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** A purchase order. Its items enter stock when it's marked received. */
@Entity
@Table(name = "purchase")
@ApiResource("purchases")
@Getter
@Setter
@NoArgsConstructor
public class Purchase {

    public enum Status { ORDERED, RECEIVED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long purchaseId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @ManyToOne
    @JoinColumn(name = "supplier_id", nullable = false)
    @JsonIgnore
    private Supplier supplier;

    @NotNull(message = "Purchase date is required")
    private LocalDate purchaseDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Status status = Status.ORDERED;

    @Size(max = 50, message = "Invoice number must be a maximum of 50 characters")
    private String invoiceNumber;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    // Sum of the items; kept by PurchaseItemService
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<PurchaseItem> items = new ArrayList<>();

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

    @JsonProperty("supplierId")
    @NotNull(message = "supplierId is required")
    public Long getSupplierId() {
        return supplier != null ? supplier.getSupplierId() : null;
    }

    @JsonProperty("supplierId")
    public void setSupplierId(Long supplierId) {
        if (supplierId == null) {
            this.supplier = null;
            return;
        }
        Supplier ref = new Supplier();
        ref.setSupplierId(supplierId);
        this.supplier = ref;
    }
}
