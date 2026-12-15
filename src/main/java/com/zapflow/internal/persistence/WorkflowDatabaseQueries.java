package com.zapflow.internal.persistence;

public class WorkflowDatabaseQueries
{
	// -------------------------------------------------------------------------
	// Control Plane Operations (called by DefaultWorkflowClient)
	// -------------------------------------------------------------------------

	protected static final String INSERT_WORKFLOW_SQL = """
			INSERT INTO workflow_instances (
			    id,
			    workflow_name,
			    workflow_version,
			    status,
			    current_step,
			    shared_context,
			    scheduled_at,
			    created_at,
			    updated_at
			)
			VALUES (
			    :id,
			    :workflowName,
			    :workflowVersion,
			    'PENDING',
			    :currentStep,
			    COALESCE(CAST(:sharedContext AS jsonb), '{}'::jsonb),
			    COALESCE(:scheduledAt, NOW()),
			    NOW(),
			    NOW()
			)
			""";

	protected static final String FIND_BY_ID_SQL = """
			SELECT id,
			       workflow_name,
			       workflow_version,
			       status,
			       current_step,
			       input_payload,
			       shared_context,
			       output_payload,
			       last_error,
			       locked_by,
			       locked_at,
			       locked_until,
			       last_heartbeat_at,
			       fencing_token,
			       attempt_count,
			       scheduled_at,
			       completed_at,
			       created_at,
			       updated_at
			FROM workflow_instances
			WHERE id = :id
			""";

	protected static final String CANCEL_WORKFLOW_SQL = """
			UPDATE workflow_instances
			SET status        = 'CANCELLED',
			    locked_by     = NULL,
			    locked_at     = NULL,
			    locked_until  = NULL,
			    fencing_token = fencing_token + 1,
			    updated_at    = NOW()
			WHERE id = :workflowId
			  AND status NOT IN ('COMPLETED', 'FAILED', 'DEAD_LETTER', 'CANCELLED')
			""";


	// -------------------------------------------------------------------------
	// Worker Plane Operations (called by Poller, Executor, Heartbeat, Recovery)
	// -------------------------------------------------------------------------
	protected static final String CLAIM_BATCH_SQL = """
			WITH expired_batch AS MATERIALIZED (
			    SELECT id
			    FROM workflow_instances
			    WHERE status = 'RUNNING'
			      AND locked_until < NOW()
			      AND workflow_name IN (:workflowNames)
			    ORDER BY locked_until ASC
			    LIMIT :batchSize
			    FOR UPDATE SKIP LOCKED
			),
			pending_batch AS MATERIALIZED (
			    SELECT id
			    FROM workflow_instances
			    WHERE status = 'PENDING'
			      AND scheduled_at <= NOW()
			      AND workflow_name IN (:workflowNames)
			    ORDER BY scheduled_at ASC, created_at ASC
			    LIMIT GREATEST(0, :batchSize - (SELECT COUNT(*) FROM expired_batch))
			    FOR UPDATE SKIP LOCKED
			),
			claimed_ids AS (
			    SELECT id FROM expired_batch
			    UNION ALL
			    SELECT id FROM pending_batch
			)
			UPDATE workflow_instances w
			SET status        = 'RUNNING',
			    locked_by     = :workerId,
			    locked_at     = NOW(),
			    locked_until  = NOW() + (:leaseMillis * INTERVAL '1 millisecond'),
				last_heartbeat_at = NOW(),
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
			          w.input_payload,
			          w.shared_context,
			          w.output_payload,
			          w.last_error,
			          w.locked_by,
			          w.locked_at,
			          w.locked_until,
			          w.last_heartbeat_at,
			          w.fencing_token,
			          w.attempt_count,
			          w.scheduled_at,
			          w.completed_at,
			          w.created_at,
			          w.updated_at
			""";

	protected static final String SEND_BATCH_HEARTBEAT_SQL = """
			UPDATE workflow_instances w
			SET locked_until      = NOW() + (:leaseMillis * INTERVAL '1 millisecond'),
			    last_heartbeat_at = NOW(),
			    updated_at        = NOW()
			FROM UNNEST(
			    CAST(:workflowIds AS uuid[]),
			    CAST(:fencingTokens AS bigint[])
			) AS req(id, fencing_token)
			WHERE w.id = req.id
			  AND w.fencing_token = req.fencing_token
			  AND w.status = 'RUNNING'
			RETURNING w.id, w.fencing_token
			""";
}
