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

/** Who the organization sells to. Shared by all its farms. */
@Entity
@Table(name = "customer")
@ApiResource("customers")
@Getter
@Setter
@NoArgsConstructor
public class Customer {

    public enum CustomerType { INDIVIDUAL, RETAILER, WHOLESALER, COOPERATIVE, PROCESSOR, EXPORTER, OTHER }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long customerId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;


    @NotNull(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CustomerType customerType = CustomerType.INDIVIDUAL;

    @Size(max = 100, message = "Contact person must be a maximum of 100 characters")
    private String contactPerson;

    @Size(max = 30, message = "Phone must be a maximum of 30 characters")
    private String phone;

    @Email(message = "Enter a valid email address")
    @Size(max = 100, message = "Email must be a maximum of 100 characters")
    private String email;

    @Size(max = 255, message = "Address must be a maximum of 255 characters")
    private String address;

    @Size(max = 255, message = "Notes must be a maximum of 255 characters")
    private String notes;
}
