package com.zapflow.internal.persistence;

import java.time.Instant;
import java.util.UUID;

import com.zapflow.api.WorkflowInstance;
import com.zapflow.api.WorkflowStatus;

/**
 * Immutable projection of a row in {@code workflow_instances}.
 */
public record WorkflowInstanceRecord(
        UUID id,
        String workflowName,
        String workflowVersion,
        WorkflowStatus status,
        String currentStep,
        String inputPayload,
        String sharedContext,
        String outputPayload,
        String lastError,
        String lockedBy,
        Instant lockedAt,
        Instant lockedUntil,
        Instant lastHeartbeatAt,
        long fencingToken,
        int attemptCount,
        Instant scheduledAt,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt
) {

	/**
	 * Projects this internal persistence record to the public {@link WorkflowInstance} view,
	 * omitting internal leasing and payload storage fields.
	 */
	public WorkflowInstance toWorkflowInstance() {
		return new WorkflowInstance(
				id,
				workflowName,
				workflowVersion,
				status,
				currentStep,
				attemptCount,
				lastError,
				createdAt,
				updatedAt,
				completedAt
		);
	}
}
