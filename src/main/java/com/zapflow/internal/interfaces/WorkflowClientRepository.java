package com.zapflow.internal.interfaces;

import com.zapflow.internal.exception.StaleFencingTokenException;
import com.zapflow.internal.persistence.WorkflowInstanceRecord;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence contract for all atomic operations on the {@code workflow_instances} table.
 * All worker-plane mutations enforce {@code (id, fencing_token)} lease ownership and
 * throw {@link StaleFencingTokenException} when a lease has been lost or cancelled.
 */
public interface WorkflowClientRepository
{

	/**
	 * Inserts a new workflow instance in PENDING state. Participates in any active
	 * caller {@code @Transactional} boundary (Transactional Outbox).
	 */
	default UUID insert(String workflowName, String workflowVersion, String entryStep, String sharedContextJson)
	{
		return insert(workflowName, workflowVersion, entryStep, sharedContextJson, null);
	}

	/**
	 * Inserts a new workflow instance in PENDING state and schedules it to begin at or after {@code scheduledAt}.
	 * Participates in any active caller {@code @Transactional} boundary (Transactional Outbox).
	 */
	UUID insert(String workflowName, String workflowVersion, String entryStep, String sharedContextJson, Instant scheduledAt);

	/**
	 * Looks up a workflow instance by ID.
	 */
	Optional<WorkflowInstanceRecord> findById(UUID id);

	/**
	 * Transitions a non-terminal workflow instance to {@code CANCELLED}, clearing any active
	 * lease and advancing {@code fencing_token} so in-flight workers fail their next heartbeat
	 * or checkpoint.
	 *
	 * @param workflowId workflow instance ID
	 * @return {@code true} if cancelled, {@code false} if not found or already in a terminal state
	 */
	boolean cancel(UUID workflowId);
}