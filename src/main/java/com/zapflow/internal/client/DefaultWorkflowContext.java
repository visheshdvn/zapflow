package com.zapflow.internal.client;

import com.zapflow.api.WorkflowContext;
import com.zapflow.internal.execution.JsonPayloadCodec;
import com.zapflow.internal.persistence.WorkflowInstanceRecord;
import com.zapflow.internal.resilience.ActiveTaskHandle;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Default {@link WorkflowContext} implementation backed directly by a Jackson {@link ObjectNode}.
 *
 * <p>Instances are scoped to a single step execution on a single virtual thread and are not
 * thread-safe for concurrent mutation. State changes are flushed to PostgreSQL only when the
 * step completes via {@link #serializeStateJson()}.</p>
 */
public final class DefaultWorkflowContext implements WorkflowContext {

	private final WorkflowInstanceRecord record;
	private final JsonPayloadCodec codec;
	private final ActiveTaskHandle leaseHandle;
	private final ObjectNode state;
	private boolean dirty = false;

	public DefaultWorkflowContext(
			WorkflowInstanceRecord record,
			JsonPayloadCodec codec,
			ActiveTaskHandle leaseHandle
	) {
		this.record = Objects.requireNonNull(record, "record must not be null");
		this.codec = Objects.requireNonNull(codec, "codec must not be null");
		this.leaseHandle = Objects.requireNonNull(leaseHandle, "leaseHandle must not be null");
		this.state = codec.readObjectNode(record.sharedContext());
	}

	// -------------------------------------------------------------------------
	// Read-Only Persisted Workflow Metadata
	// -------------------------------------------------------------------------

	@Override
	public UUID workflowId() {
		return record.id();
	}

	@Override
	public String workflowName() {
		return record.workflowName();
	}

	@Override
	public String workflowVersion() {
		return record.workflowVersion();
	}

	@Override
	public String currentStep() {
		return record.currentStep();
	}

	@Override
	public int attemptCount() {
		return record.attemptCount();
	}

	@Override
	public Instant createdAt() {
		return record.createdAt();
	}

	// -------------------------------------------------------------------------
	// Persisted Shared State (Backed by ObjectNode)
	// -------------------------------------------------------------------------

	@Override
	public void put(String key, Object value) {
		requireValidKey(key);
		state.set(key, codec.toJsonNode(value));
		dirty = true;
	}

	@Override
	public <T> T get(String key, Class<T> type) {
		requireValidKey(key);
		Objects.requireNonNull(type, "Target type must not be null");
		JsonNode node = state.get(key);
		return codec.fromJsonNode(node, type);
	}

	@Override
	public <T> Optional<T> getOptional(String key, Class<T> type) {
		return Optional.ofNullable(get(key, type));
	}

	@Override
	public <T> T getOrDefault(String key, Class<T> type, T defaultValue) {
		T value = get(key, type);
		return value != null ? value : defaultValue;
	}

	@Override
	public boolean containsKey(String key) {
		requireValidKey(key);
		return state.has(key);
	}

	@Override
	public void remove(String key) {
		requireValidKey(key);
		if (state.remove(key) != null) {
			dirty = true;
		}
	}

	@Override
	public Set<String> keys() {
		return Collections.unmodifiableSet(new LinkedHashSet<>(state.propertyNames()));
	}

	// -------------------------------------------------------------------------
	// Runtime-Only Execution Signal
	// -------------------------------------------------------------------------

	@Override
	public boolean isCancelled() {
		return leaseHandle.isZombieTerminated() || Thread.currentThread().isInterrupted();
	}

	// -------------------------------------------------------------------------
	// Internal Engine Hooks (Not exposed on com.zapflow.api.WorkflowContext)
	// -------------------------------------------------------------------------

	public boolean isDirty() {
		return dirty;
	}

	/**
	 * Returns the JSON representation of {@code shared_context} for persistence.
	 * Skips re-serialization if the step did not mutate the context.
	 */
	public String serializeStateJson() {
		if (!dirty) {
			return record.sharedContext() != null ? record.sharedContext() : "{}";
		}
		return codec.writeObjectNode(state);
	}

	private static void requireValidKey(String key) {
		if (key == null || key.isBlank()) {
			throw new IllegalArgumentException("Context key must not be null or blank");
		}
	}
}