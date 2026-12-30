package com.thoeun.agriculture.models;

/**
 * Access levels, enforced in {@link com.thoeun.agriculture.security.SecurityConfig}:
 * VIEWER can read, MANAGER can also create/update, ADMIN can also delete and manage users.
 */
public enum Role {
    ADMIN,
    MANAGER,
    VIEWER
}
