package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "sales")
public class Sales {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long saleId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @NotNull(message = "Product name is required")
    private String productName;

    @NotNull(message = "Quantity sold is required")
    @Positive(message = "Quantity sold must be positive")
    private BigDecimal quantitySold;

    @NotNull(message = "Sale date is required")
    @PastOrPresent(message = "Sale date cannot be in the future")
    private LocalDate saleDate;

    @NotNull(message = "Revenue is required")
    @Positive(message = "Revenue must be positive")
    private BigDecimal revenue;

    @NotNull(message = "Buyer name is required")
    private String buyerName;

    // Optional: the stock item sold. Its stock goes down by quantitySold (see SaleServices)
    @ManyToOne
    @JoinColumn(name = "inventory_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Inventory inventory;

    @JsonProperty("inventoryId")
    public Long getInventoryId() {
        return inventory != null ? inventory.getInventoryId() : null;
    }

    @JsonProperty("inventoryId")
    public void setInventoryId(Long inventoryId) {
        if (inventoryId == null) {
            this.inventory = null;
            return;
        }
        Inventory ref = new Inventory();
        ref.setInventoryId(inventoryId);
        this.inventory = ref;
    }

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
