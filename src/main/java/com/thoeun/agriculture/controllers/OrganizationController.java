package com.thoeun.agriculture.controllers;

import com.thoeun.agriculture.dto.organization.OrganizationRequest;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.services.organization.OrganizationService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

// Super admins only: organizations:* permission plus a SUPER_ADMIN check in the service
@RestController
@RequestMapping("${api.prefix}/organizations")
@AllArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;

    @GetMapping
    public ResponseEntity<ApiResponse> list(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Success", organizationService.list(principal.getId())));
    }

    @GetMapping("/{organizationId}")
    public ResponseEntity<ApiResponse> get(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long organizationId) {
        return ResponseEntity.ok(new ApiResponse("Found", organizationService.get(principal.getId(), organizationId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse> create(@AuthenticationPrincipal UserDetailsImpl principal,
                                              @Valid @RequestBody OrganizationRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Organization created", organizationService.create(principal.getId(), request)));
    }

    @PutMapping("/{organizationId}")
    public ResponseEntity<ApiResponse> update(@AuthenticationPrincipal UserDetailsImpl principal,
                                              @PathVariable Long organizationId, @Valid @RequestBody OrganizationRequest request) {
        return ResponseEntity.ok(new ApiResponse("Organization updated", organizationService.update(principal.getId(), organizationId, request)));
    }

    @DeleteMapping("/{organizationId}")
    public ResponseEntity<ApiResponse> delete(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long organizationId) {
        organizationService.delete(principal.getId(), organizationId);
        return ResponseEntity.ok(new ApiResponse("Organization deleted", null));
    }
}
