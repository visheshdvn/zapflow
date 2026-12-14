package com.zapflow.internal.persistence;

import java.time.Instant;
import java.util.UUID;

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
}
