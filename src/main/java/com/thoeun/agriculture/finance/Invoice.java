package com.thoeun.agriculture.finance;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.thoeun.agriculture.crud.ApiResource;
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

/** A bill to a customer. Payments against it are recorded as revenue. */
@Entity
@Table(name = "invoice")
@ApiResource("invoices")
@Getter
@Setter
@NoArgsConstructor
public class Invoice {

    public enum InvoiceStatus { DRAFT, SENT, PARTIALLY_PAID, PAID, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long invoiceId;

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

    // Numbered automatically (INV-0001) when left empty
    @Size(max = 30, message = "Invoice number must be a maximum of 30 characters")
    private String invoiceNumber;

    @NotNull(message = "Issue date is required")
    private LocalDate issueDate;

    private LocalDate dueDate;

    // DRAFT and SENT are set by the user; PARTIALLY_PAID and PAID follow the payments
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private InvoiceStatus status = InvoiceStatus.DRAFT;

    @DecimalMin(value = "0.0", message = "Tax rate can't be negative")
    @DecimalMax(value = "100.0", message = "Tax rate can't exceed 100%")
    private BigDecimal taxRate;

    // Computed from the items and payments
    private BigDecimal subtotal = BigDecimal.ZERO;

    private BigDecimal taxAmount = BigDecimal.ZERO;

    private BigDecimal total = BigDecimal.ZERO;

    private BigDecimal amountPaid = BigDecimal.ZERO;

    private BigDecimal balanceDue = BigDecimal.ZERO;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<InvoiceItem> items = new ArrayList<>();

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<Payment> payments = new ArrayList<>();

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
