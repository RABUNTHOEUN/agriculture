package com.thoeun.agriculture.market;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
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

/** One line of a customer order. */
@Entity
@Table(name = "order_item")
@ApiResource("orderItems")
@Getter
@Setter
@NoArgsConstructor
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long orderItemId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "sales_order_id", nullable = false)
    @JsonIgnore
    private SalesOrder salesOrder;

    @ManyToOne
    @JoinColumn(name = "product_id", nullable = false)
    @JsonIgnore
    private Product product;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be a positive number")
    private BigDecimal quantity;

    // Defaults to the product's price
    @DecimalMin(value = "0.0", message = "Unit price can't be negative")
    private BigDecimal unitPrice;

    // quantity × unit price, computed by the server
    private BigDecimal lineTotal;

    @JsonProperty("salesOrderId")
    @NotNull(message = "salesOrderId is required")
    public Long getSalesOrderId() {
        return salesOrder != null ? salesOrder.getSalesOrderId() : null;
    }

    @JsonProperty("salesOrderId")
    public void setSalesOrderId(Long id) {
        if (id == null) {
            this.salesOrder = null;
            return;
        }
        SalesOrder ref = new SalesOrder();
        ref.setSalesOrderId(id);
        this.salesOrder = ref;
    }

    @JsonProperty("productId")
    @NotNull(message = "productId is required")
    public Long getProductId() {
        return product != null ? product.getProductId() : null;
    }

    @JsonProperty("productId")
    public void setProductId(Long id) {
        if (id == null) {
            this.product = null;
            return;
        }
        Product ref = new Product();
        ref.setProductId(id);
        this.product = ref;
    }
}
