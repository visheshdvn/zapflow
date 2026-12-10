package com.zapflow.api;

import java.util.Objects;

/**
 * Type-safe key for reading and writing entries in {@link WorkflowContext}.
 *
 * <pre>{@code
 * public static final ContextKey<String> TENANT_ID = ContextKey.of("tenantId", String.class);
 * }</pre>
 */
public record ContextKey<T>(String name, Class<T> type) {

    public ContextKey {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Context key name must not be null or blank");
        }
        Objects.requireNonNull(type, "Context key type must not be null");
    }

    public static <T> ContextKey<T> of(String name, Class<T> type) {
        return new ContextKey<>(name, type);
    }
}