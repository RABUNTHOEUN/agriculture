package com.thoeun.agriculture.controllers;

import com.thoeun.agriculture.dto.role.PermissionCatalogResponse;
import com.thoeun.agriculture.dto.role.RoleRequest;
import com.thoeun.agriculture.response.ApiResponse;
import com.thoeun.agriculture.security.UserDetailsImpl;
import com.thoeun.agriculture.services.role.RoleService;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.CREATED;

// Requires roles:read/create/update/delete (PermissionAuthorizationManager)
@RestController
@RequestMapping("${api.prefix}/roles")
@AllArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping
    public ResponseEntity<ApiResponse> list(@AuthenticationPrincipal UserDetailsImpl principal) {
        return ResponseEntity.ok(new ApiResponse("Success", roleService.list(principal.getId())));
    }

    @GetMapping("/permissions")
    public ResponseEntity<ApiResponse> permissions() {
        return ResponseEntity.ok(new ApiResponse("Success", PermissionCatalogResponse.current()));
    }

    @GetMapping("/{roleId}")
    public ResponseEntity<ApiResponse> get(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long roleId) {
        return ResponseEntity.ok(new ApiResponse("Found", roleService.get(principal.getId(), roleId)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse> create(@AuthenticationPrincipal UserDetailsImpl principal,
                                              @Valid @RequestBody RoleRequest request) {
        return ResponseEntity.status(CREATED).body(new ApiResponse("Role created", roleService.create(principal.getId(), request)));
    }

    @PutMapping("/{roleId}")
    public ResponseEntity<ApiResponse> update(@AuthenticationPrincipal UserDetailsImpl principal,
                                              @PathVariable Long roleId, @Valid @RequestBody RoleRequest request) {
        return ResponseEntity.ok(new ApiResponse("Role updated", roleService.update(principal.getId(), roleId, request)));
    }

    @DeleteMapping("/{roleId}")
    public ResponseEntity<ApiResponse> delete(@AuthenticationPrincipal UserDetailsImpl principal, @PathVariable Long roleId) {
        roleService.delete(principal.getId(), roleId);
        return ResponseEntity.ok(new ApiResponse("Role deleted", null));
    }
}
