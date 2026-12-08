package com.zapflow.internal.persistence;

public class WorkflowDatabaseQueries
{
	// -------------------------------------------------------------------------
    // Control Plane Operations (called by DefaultWorkflowClient)
    // -------------------------------------------------------------------------

	


	// -------------------------------------------------------------------------
    // Worker Plane Operations (called by Poller, Executor, Heartbeat, Recovery)
    // -------------------------------------------------------------------------
	protected static final String CLAIM_NEXT_SQL = """
			WITH pending_batch AS (
			    SELECT id
			    FROM workflow_instances
			    WHERE status = 'PENDING'
			      AND next_retry_at <= NOW()
			      AND workflow_name IN (:workflowNames)
			    ORDER BY next_retry_at ASC, created_at ASC
			    LIMIT :batchSize
			    FOR UPDATE SKIP LOCKED
			),
			expired_batch AS (
			    SELECT id
			    FROM workflow_instances
			    WHERE status = 'RUNNING'
			      AND locked_until < NOW()
			      AND workflow_name IN (:workflowNames)
			    ORDER BY locked_until ASC, created_at ASC
			    LIMIT GREATEST(0, :batchSize - (SELECT COUNT(*) FROM pending_batch))
			    FOR UPDATE SKIP LOCKED
			),
			claimed_ids AS (
			    SELECT id FROM pending_batch
			    UNION ALL
			    SELECT id FROM expired_batch
			)
			UPDATE workflow_instances w
			SET status        = 'RUNNING',
			    locked_by     = :workerId,
			    locked_at     = NOW(),
			    locked_until  = NOW() + (:leaseMillis * INTERVAL '1 millisecond'),
			    fencing_token = w.fencing_token + 1,
			    attempt_count = w.attempt_count + 1,
			    updated_at    = NOW()
			FROM claimed_ids c
			WHERE w.id = c.id
			RETURNING w.id,
			          w.workflow_name,
			          w.workflow_version,
			          w.status,
			          w.current_step,
			          w.input_payload::text  AS input_payload,
			          w.shared_context::text AS shared_context,
			          w.output_payload::text AS output_payload,
			          w.last_error,
			          w.locked_by,
			          w.locked_until,
			          w.fencing_token,
			          w.attempt_count,
			          w.next_retry_at,
			          w.completed_at,
			          w.locked_at,
			          w.created_at,
			          w.updated_at
			""";

	protected static final String RENEW_LEASE_SQL = """
			UPDATE workflow_instances
			SET locked_until = NOW() + (:leaseMillis * INTERVAL '1 millisecond'),
			    updated_at   = NOW()
			WHERE id            = :id
			  AND status        = 'RUNNING'
			  AND fencing_token = :fencingToken
			RETURNING locked_until
			""";
}
