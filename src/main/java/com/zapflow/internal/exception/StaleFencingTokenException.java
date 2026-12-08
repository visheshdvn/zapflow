package com.zapflow.internal.exception;

import java.util.UUID;

/**
 * Thrown by {@code WorkflowInstanceRepository} when a fenced worker mutation
 * matches zero rows, indicating that the lease expired, was reclaimed by another
 * worker, or the workflow was cancelled.
 */
public class StaleFencingTokenException extends RuntimeException {

	private final UUID workflowId;
	private final long fencingToken;

	public StaleFencingTokenException(UUID workflowId, long fencingToken) {
		super("Lost lease for workflow " + workflowId + " (stale fencing_token=" + fencingToken + ")");
		this.workflowId = workflowId;
		this.fencingToken = fencingToken;
	}

	public UUID getWorkflowId() {
		return workflowId;
	}

	public long getFencingToken() {
		return fencingToken;
	}
}