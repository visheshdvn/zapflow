package com.zapflow.api;

import java.time.Instant;
import java.util.UUID;

/**
 * Read-only public snapshot of a persisted workflow instance.
 * Intentionally omits internal worker-leasing mechanics ({@code fencing_token}, {@code locked_by}, {@code locked_until}).
 */
public record WorkflowInstance(
		UUID id,
		String workflowName,
		String workflowVersion,
		WorkflowStatus status,
		String currentStep,
		int attemptCount,
		String lastError,
		Instant createdAt,
		Instant updatedAt,
		Instant completedAt
) {}