package com.thoeun.agriculture.settings;

import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.tenancy.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The current organization's settings (settings:read / settings:update). Defaults until saved. */
@RestController
@RequestMapping("${api.prefix}/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final OrganizationSettingsRepository settings;

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse> get() {
        return ResponseEntity.ok(new ApiResponse("Settings", settings.findFirstBy().orElseGet(OrganizationSettings::new)));
    }

    @PutMapping
    @Transactional
    public ResponseEntity<ApiResponse> update(@Valid @RequestBody OrganizationSettings incoming) {
        if (TenantContext.isRoot()) {
            throw new BadRequestException("Select an organization first");
        }
        OrganizationSettings current = settings.findFirstBy().orElseGet(OrganizationSettings::new);
        current.setCurrency(incoming.getCurrency());
        current.setDefaultLanguage(incoming.getDefaultLanguage());
        current.setAddress(incoming.getAddress());
        current.setPhone(incoming.getPhone());
        current.setEmail(incoming.getEmail());
        current.setTaxId(incoming.getTaxId());
        current.setInvoiceFooter(incoming.getInvoiceFooter());
        return ResponseEntity.ok(new ApiResponse("Settings saved", settings.save(current)));
    }
}
