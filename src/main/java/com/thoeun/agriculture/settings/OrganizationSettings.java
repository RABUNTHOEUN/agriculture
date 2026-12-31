package com.thoeun.agriculture.settings;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.thoeun.agriculture.crud.ApiResource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

/** One organization's preferences and business details (one row per organization). */
@Entity
@Table(name = "organization_settings")
@ApiResource("settings")
@Getter
@Setter
@NoArgsConstructor
public class OrganizationSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @JsonIgnore
    private Long settingsId;

    @TenantId
    @JsonIgnore
    @Column(name = "organization_id", unique = true)
    private Long organizationId;

    // ISO 4217, used to show money across the dashboard
    @NotNull(message = "Currency is required")
    @Pattern(regexp = "^[A-Z]{3}$", message = "Use a 3-letter currency code, e.g. USD or KHR")
    @Column(length = 3)
    private String currency = "USD";

    // Shown to members who haven't chosen a language themselves
    @NotNull(message = "Language is required")
    @Pattern(regexp = "^(km|en)$", message = "Language must be km or en")
    @Column(length = 5)
    private String defaultLanguage = "km";

    @Size(max = 255, message = "Address must be a maximum of 255 characters")
    private String address;

    @Size(max = 30, message = "Phone must be a maximum of 30 characters")
    private String phone;

    @Email(message = "Enter a valid email address")
    @Size(max = 100, message = "Email must be a maximum of 100 characters")
    private String email;

    // Printed on invoices
    @Size(max = 50, message = "Tax ID must be a maximum of 50 characters")
    private String taxId;

    @Size(max = 500, message = "Invoice footer must be a maximum of 500 characters")
    private String invoiceFooter;
}
