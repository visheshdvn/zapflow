package com.zapflow.api;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Per-instance workflow state and execution metadata exposed to {@code @WorkflowStep} methods.
 *
 * <p>Mutations via {@link #put} and {@link #remove} are buffered in memory during step execution
 * and atomically persisted to {@code workflow_instances.shared_context} when the step completes.
 * If the step fails and retries, uncommitted mutations are discarded.</p>
 */
public interface WorkflowContext {

	// -------------------------------------------------------------------------
	// Read-Only Persisted Workflow Metadata
	// -------------------------------------------------------------------------

	UUID workflowId();

	String workflowName();

	String workflowVersion();

	String currentStep();

	int attemptCount();

	Instant createdAt();

	// -------------------------------------------------------------------------
	// Persisted Shared State — Direct String Keys
	// -------------------------------------------------------------------------

	void put(String key, Object value);

	<T> T get(String key, Class<T> type);

	<T> Optional<T> getOptional(String key, Class<T> type);

	<T> T getOrDefault(String key, Class<T> type, T defaultValue);

	boolean containsKey(String key);

	void remove(String key);

	/**
	 * Returns an unmodifiable snapshot of all keys currently present in the shared context.
	 */
	Set<String> keys();

	// -------------------------------------------------------------------------
	// Persisted Shared State — Type-Safe ContextKey<T> Overloads
	// -------------------------------------------------------------------------

	default <T> void put(ContextKey<T> key, T value) {
		put(requireKey(key).name(), value);
	}

	default <T> T get(ContextKey<T> key) {
		ContextKey<T> validated = requireKey(key);
		return get(validated.name(), validated.type());
	}

	default <T> Optional<T> getOptional(ContextKey<T> key) {
		ContextKey<T> validated = requireKey(key);
		return getOptional(validated.name(), validated.type());
	}

	default <T> T getOrDefault(ContextKey<T> key, T defaultValue) {
		ContextKey<T> validated = requireKey(key);
		return getOrDefault(validated.name(), validated.type(), defaultValue);
	}

	default boolean containsKey(ContextKey<?> key) {
		return containsKey(requireKey(key).name());
	}

	default void remove(ContextKey<?> key) {
		remove(requireKey(key).name());
	}

	// -------------------------------------------------------------------------
	// Runtime-Only Execution Signal
	// -------------------------------------------------------------------------

	/**
	 * Returns {@code true} if this execution has lost its lease, been cancelled,
	 * or had its worker thread interrupted. Long-running loops should check this
	 * periodically and exit early.
	 */
	boolean isCancelled();

	private static <T> ContextKey<T> requireKey(ContextKey<T> key) {
		if (key == null) {
			throw new IllegalArgumentException("ContextKey must not be null");
		}
		return key;
	}
}