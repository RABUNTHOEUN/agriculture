package com.thoeun.agriculture.dto.role;

import com.thoeun.agriculture.security.PermissionCatalog;

import java.util.List;

/** Everything a role editor needs: resources (grouped) and the actions each supports. */
public record PermissionCatalogResponse(List<String> actions, List<PermissionCatalog.Resource> resources) {
    public static PermissionCatalogResponse current() {
        return new PermissionCatalogResponse(PermissionCatalog.ACTIONS, PermissionCatalog.RESOURCES);
    }
}
