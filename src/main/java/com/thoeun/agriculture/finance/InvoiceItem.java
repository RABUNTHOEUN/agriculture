package com.thoeun.agriculture.finance;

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

/** One line of an invoice. */
@Entity
@Table(name = "invoice_item")
@ApiResource("invoiceItems")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long invoiceItemId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "invoice_id", nullable = false)
    @JsonIgnore
    private Invoice invoice;

    @NotNull(message = "Description is required")
    @Size(min = 2, max = 150, message = "Description must be between 2 and 150 characters")
    private String description;

    @NotNull(message = "Quantity is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Quantity must be a positive number")
    private BigDecimal quantity;

    @Size(max = 20, message = "Unit must be a maximum of 20 characters")
    private String unit;

    @NotNull(message = "Unit price is required")
    @DecimalMin(value = "0.0", message = "Unit price can't be negative")
    private BigDecimal unitPrice;

    // quantity × unit price, computed by the server
    private BigDecimal lineTotal;

    @JsonProperty("invoiceId")
    @NotNull(message = "invoiceId is required")
    public Long getInvoiceId() {
        return invoice != null ? invoice.getInvoiceId() : null;
    }

    @JsonProperty("invoiceId")
    public void setInvoiceId(Long id) {
        if (id == null) {
            this.invoice = null;
            return;
        }
        Invoice ref = new Invoice();
        ref.setInvoiceId(id);
        this.invoice = ref;
    }
}
