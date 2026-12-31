package com.thoeun.agriculture.stock;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Inventory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;

/** One line of a purchase: which stock item, how many, at what price. */
@Entity
@Table(name = "purchase_item")
@ApiResource("purchaseItems")
@Getter
@Setter
@NoArgsConstructor
public class PurchaseItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long purchaseItemId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "purchase_id", nullable = false)
    @JsonIgnore
    private Purchase purchase;

    // Deleting an item is refused while purchases use it; the cascade covers deleting a whole farm
    @ManyToOne
    @JoinColumn(name = "inventory_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @JsonIgnore
    private Inventory inventory;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be a positive number")
    private BigDecimal quantity;

    @NotNull(message = "Unit price is required")
    @DecimalMin(value = "0.0", message = "Unit price can't be negative")
    private BigDecimal unitPrice;

    // quantity × unit price, computed by the server
    private BigDecimal lineTotal;

    @JsonProperty("purchaseId")
    @NotNull(message = "purchaseId is required")
    public Long getPurchaseId() {
        return purchase != null ? purchase.getPurchaseId() : null;
    }

    @JsonProperty("purchaseId")
    public void setPurchaseId(Long purchaseId) {
        if (purchaseId == null) {
            this.purchase = null;
            return;
        }
        Purchase ref = new Purchase();
        ref.setPurchaseId(purchaseId);
        this.purchase = ref;
    }

    @JsonProperty("inventoryId")
    @NotNull(message = "inventoryId is required")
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
}
