package com.thoeun.agriculture.crud;

import com.thoeun.agriculture.exceptions.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PersistenceContext;
import org.hibernate.annotations.TenantId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Create/read/update/delete for one entity, with the conventions of the hand-written services:
 * <ul>
 *   <li>create ignores a client-supplied ID, so it can't overwrite an existing row;</li>
 *   <li>{@code @ManyToOne} references arrive as ID-only stubs (e.g. {"farmId": 3}) and are loaded
 *       before saving. Loads go through the tenant filter, so another organization's record is a 404;</li>
 *   <li>updates copy the editable fields onto the loaded entity (never the ID, the tenant column,
 *       child collections or {@link #notEditable()} fields).</li>
 * </ul>
 * Subclasses add rules and side effects through the hooks.
 */
public abstract class CrudService<E> {

    @PersistenceContext
    protected EntityManager entityManager;

    protected final JpaRepository<E, Long> repository;
    private final Class<E> type;
    private final String name;
    private final Field idField;

    protected CrudService(JpaRepository<E, Long> repository, Class<E> type, String name) {
        this.repository = repository;
        this.type = type;
        this.name = name;
        this.idField = fields(type).stream().filter(f -> f.isAnnotationPresent(Id.class)).findFirst()
                .orElseThrow(() -> new IllegalStateException(type.getSimpleName() + " has no @Id field"));
    }

    @Transactional(readOnly = true)
    public List<E> list() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public E get(Long id) {
        return repository.findById(id).orElseThrow(() -> new ResourceNotFoundException(name + " not found"));
    }

    @Transactional
    public E create(E entity) {
        write(idField, entity, null);
        resolveReferences(entity);
        validate(entity, null);
        E saved = repository.save(entity);
        afterCreate(saved);
        return saved;
    }

    @Transactional
    public E update(Long id, E incoming) {
        E existing = get(id);
        resolveReferences(incoming);
        validate(incoming, existing);
        E previous = snapshot(existing);
        copyEditable(incoming, existing);
        E saved = repository.save(existing);
        afterUpdate(saved, previous);
        return saved;
    }

    @Transactional
    public void delete(Long id) {
        E entity = get(id);
        beforeDelete(entity);
        repository.delete(entity);
        repository.flush();
        afterDelete(entity);
    }

    // ---------- hooks ----------

    /** Business rules; throw BadRequestException/AlreadyExistsException. {@code existing} is null on create. */
    protected void validate(E incoming, E existing) {
    }

    protected void afterCreate(E saved) {
    }

    /** {@code previous} is a detached copy of the entity as it was before the update. */
    protected void afterUpdate(E saved, E previous) {
    }

    protected void beforeDelete(E entity) {
    }

    protected void afterDelete(E entity) {
    }

    /** Field names an update must keep (e.g. creation timestamps, server-computed totals). */
    protected Set<String> notEditable() {
        return Set.of("createdAt");
    }

    // ---------- internals ----------

    private void resolveReferences(E entity) {
        for (Field field : fields(type)) {
            if (!field.isAnnotationPresent(ManyToOne.class)) {
                continue;
            }
            Object stub = read(field, entity);
            if (stub == null) {
                continue;
            }
            Object refId = entityManager.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(stub);
            if (refId == null) {
                write(field, entity, null);
                continue;
            }
            Object loaded = entityManager.find(field.getType(), refId);
            if (loaded == null) {
                throw new ResourceNotFoundException(readable(field.getType().getSimpleName()) + " not found");
            }
            write(field, entity, loaded);
        }
    }

    private void copyEditable(E from, E to) {
        Set<String> keep = notEditable();
        for (Field field : fields(type)) {
            if (field.equals(idField) || field.isAnnotationPresent(TenantId.class) || keep.contains(field.getName())
                    || Collection.class.isAssignableFrom(field.getType())) {
                continue;
            }
            write(field, to, read(field, from));
        }
    }

    private E snapshot(E entity) {
        try {
            E copy = type.getDeclaredConstructor().newInstance();
            for (Field field : fields(type)) {
                if (!Collection.class.isAssignableFrom(field.getType())) {
                    write(field, copy, read(field, entity));
                }
            }
            return copy;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(type.getSimpleName() + " needs a no-argument constructor", e);
        }
    }

    private static List<Field> fields(Class<?> type) {
        List<Field> all = new ArrayList<>();
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) && !Modifier.isTransient(f.getModifiers())) {
                    f.setAccessible(true);
                    all.add(f);
                }
            }
        }
        return all;
    }

    private static Object read(Field field, Object target) {
        try {
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void write(Field field, Object target, Object value) {
        try {
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    // "HealthRecords" → "Health records"
    private static String readable(String simpleName) {
        String spaced = simpleName.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase();
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }
}
