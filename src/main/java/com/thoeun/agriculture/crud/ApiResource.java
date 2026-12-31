package com.thoeun.agriculture.crud;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The permission catalog key (= first API path segment) an entity is served under.
 * Read by the audit listener, so annotated entities are audited without other changes.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiResource {
    String value();
}
