package com.thoeun.agriculture.audit;

/** Audit actions. Data changes use CREATE/UPDATE/DELETE; the rest are explicit events. */
public final class AuditAction {

    private AuditAction() {
    }

    public static final String CREATE = "CREATE";
    public static final String UPDATE = "UPDATE";
    public static final String DELETE = "DELETE";

    public static final String SIGN_UP = "SIGN_UP";
    public static final String LOGIN = "LOGIN";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    public static final String LOGOUT = "LOGOUT";
    public static final String LOGOUT_ALL = "LOGOUT_ALL";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String TWO_FACTOR_ENABLED = "TWO_FACTOR_ENABLED";
    public static final String TWO_FACTOR_DISABLED = "TWO_FACTOR_DISABLED";
    public static final String TWO_FACTOR_RESET = "TWO_FACTOR_RESET";
    public static final String RECOVERY_CODES_REGENERATED = "RECOVERY_CODES_REGENERATED";
    public static final String PASSKEY_ADDED = "PASSKEY_ADDED";
    public static final String PASSKEY_REMOVED = "PASSKEY_REMOVED";
    public static final String ROLES_CHANGED = "ROLES_CHANGED";
    public static final String PERMISSIONS_CHANGED = "PERMISSIONS_CHANGED";
}
