-- ZapFlow PostgreSQL schema
-- Single unified table for linear, single-task-per-workflow execution.

CREATE TABLE IF NOT EXISTS workflow_instances (
    id                  UUID         PRIMARY KEY,
    workflow_name       VARCHAR(255) NOT NULL,
    workflow_version    INTEGER      NOT NULL,
    status              VARCHAR(32)  NOT NULL, -- PENDING, RUNNING, COMPLETED, FAILED, DEAD_LETTER
    current_step        VARCHAR(255) NOT NULL,
    input_payload       JSONB,
    shared_context      JSONB        NOT NULL DEFAULT '{}'::jsonb,
    output_payload      JSONB,
    last_error          TEXT,
    locked_by           VARCHAR(255),
    locked_until        TIMESTAMPTZ,
    fencing_token       BIGINT       NOT NULL DEFAULT 0,
    attempt_count       INT          NOT NULL DEFAULT 0,
    next_retry_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ,
    locked_at           TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- Fast SKIP LOCKED polling for ready tasks
CREATE INDEX IF NOT EXISTS idx_workflow_instances_poll
    ON workflow_instances (next_retry_at, created_at)
    WHERE status = 'PENDING';

-- Fast expired-lease detection & dead-letter sweeping
CREATE INDEX IF NOT EXISTS idx_workflow_instances_locked_until
    ON workflow_instances (locked_until)
    WHERE status = 'RUNNING';
