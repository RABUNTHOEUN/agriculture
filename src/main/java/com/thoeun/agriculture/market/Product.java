package com.thoeun.agriculture.market;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Farm;
import com.thoeun.agriculture.models.Inventory;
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

/** Something the farm sells, with its price. Linked to a stock item to show availability and deduct deliveries. */
@Entity
@Table(name = "product")
@ApiResource("products")
@Getter
@Setter
@NoArgsConstructor
public class Product {

    public enum ProductCategory { GRAIN, VEGETABLE, FRUIT, LIVESTOCK, DAIRY, EGGS, PROCESSED, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long productId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @ManyToOne
    @JoinColumn(name = "inventory_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    @JsonIgnore
    private Inventory inventory;

    @NotNull(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ProductCategory category = ProductCategory.OTHER;

    @Size(max = 500, message = "Description must be a maximum of 500 characters")
    private String description;

    @Size(max = 20, message = "Unit must be a maximum of 20 characters")
    private String unit;

    @NotNull(message = "Price is required")
    @DecimalMin(value = "0.0", message = "Price can't be negative")
    private BigDecimal price;

    // Shown in the catalog and orderable
    private boolean published = true;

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
