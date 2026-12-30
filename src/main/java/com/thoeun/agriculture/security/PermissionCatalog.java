package com.thoeun.agriculture.security;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Every permission the API knows, as {@code <resource>:<action>} where the resource is
 * the first path segment under {@code /api/v1} and the action follows the HTTP method
 * (GET read, POST create, PUT update, DELETE delete). Enforced for every request by
 * {@link PermissionAuthorizationManager}.
 */
public final class PermissionCatalog {

    private PermissionCatalog() {
    }

    public static final List<String> ACTIONS = List.of("read", "create", "update", "delete");

    public record Resource(String key, String label, String group) {
    }

    public static final List<Resource> RESOURCES = List.of(
            new Resource("farms", "Farms", "Farm operations"),
            new Resource("fields", "Fields", "Farm operations"),
            new Resource("crops", "Crops", "Farm operations"),
            new Resource("soils", "Soil tests", "Farm operations"),
            new Resource("irrigation", "Irrigation", "Farm operations"),
            new Resource("livestock", "Livestock", "Livestock"),
            new Resource("healthRecords", "Health records", "Livestock"),
            new Resource("sales", "Sales", "Finance"),
            new Resource("expenses", "Expenses", "Finance"),
            new Resource("revenue", "Revenue", "Finance"),
            new Resource("inventories", "Inventory", "Finance"),
            new Resource("marketPrices", "Market prices", "Finance"),
            new Resource("sustainabilityPractices", "Sustainability practices", "Sustainability"),
            new Resource("certifications", "Certifications", "Sustainability"),
            new Resource("weatherData", "Weather", "Sustainability"),
            new Resource("users", "Users", "Administration"),
            new Resource("roles", "Roles & permissions", "Administration"));

    public static final Set<String> ALL = RESOURCES.stream()
            .flatMap(r -> ACTIONS.stream().map(a -> r.key() + ":" + a))
            .collect(Collectors.toCollection(LinkedHashSet::new));

    public static boolean isResource(String key) {
        return RESOURCES.stream().anyMatch(r -> r.key().equals(key));
    }

    /** Farm data only (everything except Administration). */
    public static Set<String> farmData(String... actions) {
        List<String> wanted = List.of(actions);
        return RESOURCES.stream()
                .filter(r -> !r.group().equals("Administration"))
                .flatMap(r -> wanted.stream().map(a -> r.key() + ":" + a))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
