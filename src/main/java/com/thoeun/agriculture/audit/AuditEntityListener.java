package com.thoeun.agriculture.audit;

import com.thoeun.agriculture.crud.ApiResource;
import com.thoeun.agriculture.models.Organization;
import com.thoeun.agriculture.tenancy.TenantContext;
import org.hibernate.event.spi.EventSource;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.hibernate.proxy.HibernateProxy;
import org.hibernate.type.Type;

import java.math.BigDecimal;
import java.time.temporal.Temporal;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static java.util.Map.entry;

/**
 * Records every create, update and delete a signed-in user makes, for the entities in
 * {@link #RESOURCES}. Changes by devices, schedulers and startup code have no user and
 * aren't recorded. Updates store a field-level diff; secrets and bookkeeping fields are
 * left out. Collections (a user's roles, a role's permissions) are audited explicitly by
 * their services.
 */
public class AuditEntityListener implements PostInsertEventListener, PostUpdateEventListener, PostDeleteEventListener {

    /**
     * Entity class → permission catalog key, for entities written before {@link ApiResource}.
     * Annotated entities are audited automatically; others (tokens, readings, …) aren't.
     */
    private static final Map<String, String> RESOURCES = Map.ofEntries(
            entry("Farm", "farms"),
            entry("Field", "fields"),
            entry("Crop", "crops"),
            entry("Soil", "soils"),
            entry("Irrigation", "irrigation"),
            entry("Livestock", "livestock"),
            entry("HealthRecords", "healthRecords"),
            entry("Sales", "sales"),
            entry("Expenses", "expenses"),
            entry("Revenue", "revenue"),
            entry("Inventory", "inventories"),
            entry("MarketPrices", "marketPrices"),
            entry("SustainabilityPractices", "sustainabilityPractices"),
            entry("Certifications", "certifications"),
            entry("WeatherData", "weatherData"),
            entry("IotDevice", "devices"),
            entry("Alert", "alerts"),
            entry("AlertRule", "alertRules"),
            entry("DeviceCommand", "deviceCommands"),
            entry("AutomationRule", "automations"),
            entry("User", "users"),
            entry("Role", "roles"),
            entry("Organization", "organizations"));

    private static final Set<String> IGNORED = Set.of(
            "password", "apiKeyHash", "totpSecret", "totpLastStep", "totpEnabled", "tokenVersion", "webauthnUserHandle",
            "failedLoginAttempts", "lastLoginAt", "lastSeenAt", "batteryLevel", "signalStrength", "firmwareVersion",
            "lastValue", "lastTriggeredAt", "triggerCount", "sentAt",
            "organizationId", "organization", "createdAt", "updatedAt");

    /** Properties tried in order to name a record in the log. */
    private static final List<String> LABELS = List.of(
            "name", "fieldName", "cropName", "productName", "practiceName", "certificationName", "username",
            "diagnosis", "expenseType", "animalType", "action", "message", "testDate", "irrigationDate", "weatherDate");

    private final AuditWriter writer;

    public AuditEntityListener(AuditWriter writer) {
        this.writer = writer;
    }

    @Override
    public void onPostInsert(PostInsertEvent event) {
        String resource = resourceOf(event.getEntity());
        if (resource == null || AuditWriter.currentUser().isEmpty()) {
            return;
        }
        Map<String, Object> changes = snapshot(event.getPersister(), event.getState(), event.getSession(), "to");
        write(AuditAction.CREATE, resource, event.getId(), event.getEntity(), event.getPersister(), event.getState(), event.getSession(), changes);
    }

    @Override
    public void onPostUpdate(PostUpdateEvent event) {
        String resource = resourceOf(event.getEntity());
        if (resource == null || AuditWriter.currentUser().isEmpty()) {
            return;
        }
        EntityPersister persister = event.getPersister();
        String[] names = persister.getPropertyNames();
        Type[] types = persister.getPropertyTypes();
        Object[] before = event.getOldState();
        Object[] after = event.getState();
        Map<String, Object> changes = new LinkedHashMap<>();
        for (int i = 0; i < names.length; i++) {
            if (skip(names[i], types[i])) {
                continue;
            }
            Object to = normalize(after[i], types[i], event.getSession());
            Object from = before == null ? null : normalize(before[i], types[i], event.getSession());
            if (before == null || !Objects.equals(from, to)) {
                changes.put(propertyKey(names[i], types[i]), change(from, to));
            }
        }
        // Only ignored fields changed (sign-in bookkeeping, device status, password hash)
        if (changes.isEmpty()) {
            return;
        }
        write(AuditAction.UPDATE, resource, event.getId(), event.getEntity(), persister, after, event.getSession(), changes);
    }

    @Override
    public void onPostDelete(PostDeleteEvent event) {
        String resource = resourceOf(event.getEntity());
        if (resource == null || AuditWriter.currentUser().isEmpty()) {
            return;
        }
        Map<String, Object> changes = snapshot(event.getPersister(), event.getDeletedState(), event.getSession(), "from");
        write(AuditAction.DELETE, resource, event.getId(), event.getEntity(), event.getPersister(), event.getDeletedState(), event.getSession(), changes);
    }

    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }

    private void write(String action, String resource, Object id, Object entity, EntityPersister persister, Object[] state,
                       EventSource session, Map<String, Object> changes) {
        writer.write(new AuditWriter.Entry(action, resource, id instanceof Number n ? n.longValue() : null,
                label(persister, state), organizationOf(entity, id, persister, state, session), changes, null, null));
    }

    private static String resourceOf(Object entity) {
        Class<?> type = entity instanceof HibernateProxy proxy ? proxy.getHibernateLazyInitializer().getPersistentClass() : entity.getClass();
        ApiResource annotated = type.getAnnotation(ApiResource.class);
        return annotated != null ? annotated.value() : RESOURCES.get(type.getSimpleName());
    }

    private static Map<String, Object> snapshot(EntityPersister persister, Object[] state, EventSource session, String side) {
        String[] names = persister.getPropertyNames();
        Type[] types = persister.getPropertyTypes();
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < names.length; i++) {
            if (skip(names[i], types[i])) {
                continue;
            }
            Object value = normalize(state[i], types[i], session);
            if (value != null) {
                values.put(propertyKey(names[i], types[i]), Map.of(side, value));
            }
        }
        return values;
    }

    private static boolean skip(String name, Type type) {
        return IGNORED.contains(name) || type.isCollectionType();
    }

    // Associations appear under the ID name the API uses: farm → farmId
    private static String propertyKey(String name, Type type) {
        return type.isEntityType() ? name + "Id" : name;
    }

    private static Map<String, Object> change(Object from, Object to) {
        Map<String, Object> change = new LinkedHashMap<>();
        change.put("from", from);
        change.put("to", to);
        return change;
    }

    /** JSON-friendly, comparable values: associations become IDs, decimals numbers, dates strings. */
    private static Object normalize(Object value, Type type, EventSource session) {
        if (value == null) {
            return null;
        }
        if (type.isEntityType()) {
            return entityId(value, session);
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.doubleValue();
        }
        if (value instanceof Number || value instanceof Boolean || value instanceof String
                || value instanceof Map<?, ?> || value instanceof Collection<?>) {
            return value;
        }
        if (value instanceof Enum<?> e) {
            return e.name();
        }
        if (value instanceof Temporal) {
            return value.toString();
        }
        return value.toString();
    }

    private static Object entityId(Object entity, EventSource session) {
        if (entity instanceof HibernateProxy proxy) {
            return proxy.getHibernateLazyInitializer().getIdentifier();
        }
        return session.getEntityPersister(null, entity).getIdentifier(entity, session);
    }

    private static String label(EntityPersister persister, Object[] state) {
        String[] names = persister.getPropertyNames();
        for (String candidate : LABELS) {
            for (int i = 0; i < names.length; i++) {
                if (names[i].equals(candidate) && state[i] != null && !state[i].toString().isBlank()) {
                    return state[i].toString();
                }
            }
        }
        return null;
    }

    /** The organization the record belongs to: its tenant column, its organization, or the request's. */
    private static Long organizationOf(Object entity, Object id, EntityPersister persister, Object[] state, EventSource session) {
        if (entity instanceof Organization) {
            return id instanceof Number n ? n.longValue() : null;
        }
        String[] names = persister.getPropertyNames();
        Type[] types = persister.getPropertyTypes();
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals("organizationId") && state[i] instanceof Number n && n.longValue() > 0) {
                return n.longValue();
            }
            if (names[i].equals("organization")) {
                Object org = normalize(state[i], types[i], session);
                // Users and roles without an organization are platform-level
                return org instanceof Number n ? n.longValue() : null;
            }
        }
        Long tenant = TenantContext.current();
        return tenant > 0 ? tenant : null;
    }
}
