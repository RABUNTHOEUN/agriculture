package com.thoeun.agriculture.market;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.finance.Customer;
import com.thoeun.agriculture.models.Farm;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.TenantId;

/** A customer's order. Delivering it takes the products out of stock; it can be turned into an invoice. */
@Entity
@Table(name = "sales_order")
@ApiResource("salesOrders")
@Getter
@Setter
@NoArgsConstructor
public class SalesOrder {

    public enum OrderStatus { PENDING, CONFIRMED, DELIVERED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long salesOrderId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "farm_id", nullable = false)
    @JsonIgnore
    private Farm farm;

    @ManyToOne
    @JoinColumn(name = "customer_id", nullable = false)
    @JsonIgnore
    private Customer customer;

    // Numbered automatically (SO-0001) when left empty
    @Size(max = 30, message = "Order number must be a maximum of 30 characters")
    private String orderNumber;

    @NotNull(message = "Order date is required")
    private LocalDate orderDate;

    private LocalDate deliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OrderStatus status = OrderStatus.PENDING;

    // Sum of the items; kept by the server
    private BigDecimal total = BigDecimal.ZERO;

    // The invoice created from this order (server-managed)
    private Long invoiceId;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @OneToMany(mappedBy = "salesOrder", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<OrderItem> items = new ArrayList<>();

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

    @JsonProperty("customerId")
    @NotNull(message = "customerId is required")
    public Long getCustomerId() {
        return customer != null ? customer.getCustomerId() : null;
    }

    @JsonProperty("customerId")
    public void setCustomerId(Long id) {
        if (id == null) {
            this.customer = null;
            return;
        }
        Customer ref = new Customer();
        ref.setCustomerId(id);
        this.customer = ref;
    }
}
