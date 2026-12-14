package com.zapflow.internal.interfaces;

import com.zapflow.internal.exception.StaleFencingTokenException;
import com.zapflow.internal.persistence.WorkflowInstanceRecord;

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
	UUID insert(String workflowName, String workflowVersion, String entryStep, String sharedContextJson);

	/**
	 * Looks up a workflow instance by ID.
	 */
	Optional<WorkflowInstanceRecord> findById(UUID id);

	/**
	 * Transitions a non-terminal workflow instance to CANCELLED.
	 *
	 * @return {@code true} if cancelled, {@code false} if not found or already terminal
	 */
	boolean cancel(UUID workflowId);
}