package com.thoeun.agriculture.livestockcare;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Inventory;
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

/** Milk, eggs, wool and other produce from animals. Produce can be added to stock. */
@Entity
@Table(name = "production_record")
@ApiResource("productionRecords")
@Getter
@Setter
@NoArgsConstructor
public class ProductionRecord {

    public enum ProductType { MILK, EGGS, MEAT, WOOL, HONEY, MANURE, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long productionRecordId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @ManyToOne
    @JoinColumn(name = "livestock_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Livestock livestock;

    @ManyToOne
    @JoinColumn(name = "inventory_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Inventory inventory;

    @NotNull(message = "Date is required")
    @PastOrPresent(message = "Date cannot be in the future")
    private LocalDate recordDate;

    @NotNull(message = "Product is required")
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ProductType productType;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be a positive number")
    private BigDecimal quantity;

    @Size(max = 20, message = "Unit must be a maximum of 20 characters")
    private String unit;

    @Size(max = 30, message = "Quality must be a maximum of 30 characters")
    private String quality;

    @Size(max = 100, message = "Animal group must be a maximum of 100 characters")
    private String animalGroup;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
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

    @JsonProperty("livestockId")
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

    @JsonProperty("inventoryId")
    public Long getInventoryId() {
        return inventory != null ? inventory.getInventoryId() : null;
    }

    @JsonProperty("inventoryId")
    public void setInventoryId(Long id) {
        if (id == null) {
            this.inventory = null;
            return;
        }
        Inventory ref = new Inventory();
        ref.setInventoryId(id);
        this.inventory = ref;
    }
}
