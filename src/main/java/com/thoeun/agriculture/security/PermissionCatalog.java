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

    /** {@code actions} defaults to all four; read-only resources (e.g. the audit log) list fewer. */
    public record Resource(String key, String label, String group, List<String> actions) {
        public Resource(String key, String label, String group) {
            this(key, label, group, ACTIONS);
        }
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
            new Resource("devices", "Devices", "IoT"),
            new Resource("alerts", "Alerts", "IoT"),
            new Resource("alertRules", "Alert rules", "IoT"),
            new Resource("deviceCommands", "Device commands", "IoT"),
            new Resource("automations", "Automations", "IoT"),
            new Resource("users", "Users", "Administration"),
            new Resource("roles", "Roles & permissions", "Administration"),
            new Resource("auditLogs", "Audit log", "Administration", List.of("read")),
            // Platform level: only the super admin manages organizations
            new Resource("organizations", "Organizations", "Platform"));

    public static final Set<String> ALL = RESOURCES.stream()
            .flatMap(r -> r.actions().stream().map(a -> r.key() + ":" + a))
            .collect(Collectors.toCollection(LinkedHashSet::new));

    public static boolean isResource(String key) {
        return RESOURCES.stream().anyMatch(r -> r.key().equals(key));
    }

    /** Organization-scoped business data (everything except Administration and Platform). */
    public static boolean isFarmData(String key) {
        return RESOURCES.stream().anyMatch(r -> r.key().equals(key) && isFarmDataGroup(r.group()));
    }

    private static boolean isFarmDataGroup(String group) {
        return !group.equals("Administration") && !group.equals("Platform");
    }

    /** Everything an organization's own admin may hold: all but platform permissions. */
    public static Set<String> organizationAdmin() {
        return RESOURCES.stream()
                .filter(r -> !r.group().equals("Platform"))
                .flatMap(r -> r.actions().stream().map(a -> r.key() + ":" + a))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Every resource of one group, with the given actions. */
    public static Set<String> group(String group, String... actions) {
        List<String> wanted = List.of(actions);
        return RESOURCES.stream()
                .filter(r -> r.group().equals(group))
                .flatMap(r -> wanted.stream().filter(r.actions()::contains).map(a -> r.key() + ":" + a))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Farm data only (everything except Administration and Platform). */
    public static Set<String> farmData(String... actions) {
        List<String> wanted = List.of(actions);
        return RESOURCES.stream()
                .filter(r -> isFarmDataGroup(r.group()))
                .flatMap(r -> wanted.stream().filter(r.actions()::contains).map(a -> r.key() + ":" + a))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
