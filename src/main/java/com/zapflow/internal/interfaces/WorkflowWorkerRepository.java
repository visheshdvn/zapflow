package com.zapflow.internal.interfaces;

import com.zapflow.internal.exception.StaleFencingTokenException;
import com.zapflow.internal.models.LeaseKey;
import com.zapflow.internal.persistence.WorkflowInstanceRecord;

import java.time.Duration;
import java.util.*;

/**
 * Persistence contract for all atomic operations on the {@code workflow_instances} table.
 * All worker-plane mutations enforce {@code (id, fencing_token)} lease ownership and
 * throw {@link StaleFencingTokenException} when a lease has been lost or cancelled.
 */
public interface WorkflowWorkerRepository
{

	/**
	 * Atomically claims one eligible PENDING or lease-expired RUNNING workflow matching
	 * {@code registeredWorkflows} using {@code FOR UPDATE SKIP LOCKED}, incrementing
	 * {@code fencing_token} and {@code attempt}.
	 */
	List<WorkflowInstanceRecord> claimTasks(
			String workerId,
			Duration leaseDuration,
			int batchSize,
			Collection<String> registeredWorkflows
	);

	/**
	 * Renews leases in batch for all matching {@code (id, fencing_token)} pairs still
	 * in RUNNING state.
	 *
	 * @return the subset of {@link LeaseKey}s successfully renewed
	 */
	List<LeaseKey> sendHeartbeat(List<LeaseKey> leases, Duration leaseDuration);

	/**
	 * Advances a RUNNING workflow to {@code nextStepName}, persisting the completed step's
	 * output and any updated shared context.
	 *
	 * @throws StaleFencingTokenException if {@code (id, fencingToken)} no longer owns the lease
	 */
	void checkpointStep(
			UUID id,
			long fencingToken,
			String completedStepName,
			String nextStepName,
			String stepOutputJson,
			String updatedSharedContextJson
	);

	/**
	 * Marks a RUNNING workflow COMPLETED after its terminal step finishes.
	 *
	 * @throws StaleFencingTokenException if {@code (id, fencingToken)} no longer owns the lease
	 */
	void markCompleted(
			UUID id,
			long fencingToken,
			String completedStepName,
			String stepOutputJson,
			String updatedSharedContextJson
	);

	/**
	 * Reschedules the current step back to PENDING with a backoff delay after a retryable failure.
	 *
	 * @throws StaleFencingTokenException if {@code (id, fencingToken)} no longer owns the lease
	 */
	void rescheduleRetry(
			UUID id,
			long fencingToken,
			Duration backoffDelay,
			String errorMessage
	);

	/**
	 * Moves a RUNNING workflow to DEAD_LETTER when retries are exhausted.
	 *
	 * @throws StaleFencingTokenException if {@code (id, fencingToken)} no longer owns the lease
	 */
	void markDeadLetter(
			UUID id,
			long fencingToken,
			String errorMessage
	);

	/**
	 * Releases in-flight leases back to PENDING during graceful shutdown without
	 * penalizing {@code attempt} counts, guarded by {@code (id, fencing_token)}.
	 *
	 * @return number of leases released
	 */
	int releaseLeases(List<LeaseKey> leases);
}