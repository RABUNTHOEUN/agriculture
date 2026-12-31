package com.thoeun.agriculture.models;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.stock.ItemCategory;
import com.thoeun.agriculture.stock.StockMovement;
import com.thoeun.agriculture.stock.Warehouse;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "inventory")
@ApiResource("inventories")
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long inventoryId;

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
    @Size(min = 3, max = 100, message = "Product name must be between 3 and 100 characters")
    private String productName;

    // Stock on hand. Set once on create (opening stock); afterwards only stock movements change it
    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", message = "Quantity can't be negative")
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemCategory category = ItemCategory.OTHER;

    // e.g. kg, L, bags
    @Size(max = 20, message = "Unit must be a maximum of 20 characters")
    private String unit;

    // Below this the item shows as low on stock
    @DecimalMin(value = "0.0", message = "Reorder level can't be negative")
    private BigDecimal reorderLevel;

    @ManyToOne
    @JoinColumn(name = "warehouse_id")
    @JsonIgnore
    private Warehouse warehouse;

    @OneToMany(mappedBy = "inventory", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<StockMovement> movements = new ArrayList<>();

    @NotNull(message = "Available from date is required")
    @PastOrPresent(message = "Available from date cannot be in the future")
    private LocalDate availableFrom;

    @NotNull(message = "Price per unit is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Price per unit must be greater than zero")
    private BigDecimal pricePerUnit;

    // Getters and Setters

    // The parent is exposed and accepted as a plain ID, e.g. {"farmId": 1}
    @JsonProperty("farmId")
    @NotNull(message = "farmId is required")
    public Long getFarmId() {
        return farm != null ? farm.getFarmId() : null;
    }

    @JsonProperty("warehouseId")
    public Long getWarehouseId() {
        return warehouse != null ? warehouse.getWarehouseId() : null;
    }

    @JsonProperty("warehouseId")
    public void setWarehouseId(Long warehouseId) {
        if (warehouseId == null) {
            this.warehouse = null;
            return;
        }
        Warehouse ref = new Warehouse();
        ref.setWarehouseId(warehouseId);
        this.warehouse = ref;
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
