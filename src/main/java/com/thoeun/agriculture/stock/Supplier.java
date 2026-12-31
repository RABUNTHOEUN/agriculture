package com.thoeun.agriculture.stock;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.thoeun.agriculture.crud.ApiResource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

/** Who the organization buys from. Shared by all its farms. */
@Entity
@Table(name = "supplier")
@ApiResource("suppliers")
@Getter
@Setter
@NoArgsConstructor
public class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long supplierId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @NotNull(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemCategory category = ItemCategory.OTHER;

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
