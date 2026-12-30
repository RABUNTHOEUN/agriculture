package com.thoeun.agriculture.tenancy;

/**
 * The organization the current request works in, read by Hibernate through
 * {@link TenantResolver}. Set by {@link TenantFilter}; unset means "system" (root),
 * e.g. startup seeders and the authentication lookups that run before it.
 */
public final class TenantContext {

    /** Root: Hibernate doesn't filter by organization. Only the super admin and system code get this. */
    public static final Long ROOT = 0L;
    /** A user with no organization: matches no rows. */
    public static final Long NONE = -1L;

    private static final ThreadLocal<Long> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static Long current() {
        Long tenant = CURRENT.get();
        return tenant == null ? ROOT : tenant;
    }

    public static boolean isRoot() {
        return ROOT.equals(current());
    }

    public static void set(Long tenant) {
        CURRENT.set(tenant);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
