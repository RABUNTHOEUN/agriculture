package com.thoeun.agriculture.stock;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Inventory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One change to an item's stock. Manual movements (counts, losses, use on the farm) are made
 * here; purchases and sales record theirs automatically (source PURCHASE / SALE / OPENING) and
 * can only be changed through them.
 */
@Entity
@Table(name = "stock_movement")
@ApiResource("stockMovements")
@Getter
@Setter
@NoArgsConstructor
public class StockMovement {

    public enum MovementType { IN, OUT }

    public enum Source { MANUAL, OPENING, PURCHASE, SALE, FEED, PRODUCTION, ORDER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long stockMovementId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "inventory_id", nullable = false)
    @JsonIgnore
    private Inventory inventory;

    @NotNull(message = "Type is required")
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private MovementType movementType;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be a positive number")
    private BigDecimal quantity;

    @NotNull(message = "Date is required")
    private LocalDate movementDate;

    @Size(max = 255, message = "Reason must be a maximum of 255 characters")
    private String reason;

    // Set by the server
    @Enumerated(EnumType.STRING)
    @Column(length = 12)
    private Source source = Source.MANUAL;

    private Long sourceId;

    // Stock right after this movement
    private BigDecimal balanceAfter;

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

    /** Signed effect on the stock. */
    public BigDecimal delta() {
        return movementType == MovementType.IN ? quantity : quantity.negate();
    }
}
