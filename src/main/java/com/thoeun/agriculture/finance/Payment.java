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

/** Money received against an invoice. Each payment is also recorded as revenue. */
@Entity
@Table(name = "payment")
@ApiResource("payments")
@Getter
@Setter
@NoArgsConstructor
public class Payment {

    public enum PaymentMethod { CASH, BANK_TRANSFER, MOBILE_MONEY, CHEQUE, CARD, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long paymentId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @ManyToOne
    @JoinColumn(name = "invoice_id", nullable = false)
    @JsonIgnore
    private Invoice invoice;

    @NotNull(message = "Payment date is required")
    @PastOrPresent(message = "Payment date cannot be in the future")
    private LocalDate paymentDate;

    @NotNull(message = "Amount is required")
    @DecimalMin(value = "0.0", inclusive = false, message = "Amount must be a positive number")
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentMethod method = PaymentMethod.CASH;

    @Size(max = 50, message = "Reference must be a maximum of 50 characters")
    private String reference;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;

    // The revenue recorded for this payment (server-managed)
    private Long revenueId;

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
