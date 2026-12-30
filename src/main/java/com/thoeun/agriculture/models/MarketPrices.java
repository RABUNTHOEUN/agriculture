package com.thoeun.agriculture.models;

import org.hibernate.annotations.TenantId;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "market_prices")
public class MarketPrices {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long marketPriceId;

    // Owning organization: stamped and filtered automatically by Hibernate (tenancy/TenantResolver)
    @TenantId
    @JsonIgnore
    @Column(name = "organization_id")
    private Long organizationId;

    @NotNull(message = "Product name is required")
    private String productName;

    @NotNull(message = "Market location is required")
    private String marketLocation;

    @NotNull(message = "Price is required")
    @Positive(message = "Price must be positive")
    private BigDecimal price;

    @NotNull(message = "Date recorded is required")
    @PastOrPresent(message = "Date recorded cannot be in the future")
    private LocalDate dateRecorded;

    // Getters and Setters
}
