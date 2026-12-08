-- ZapFlow PostgreSQL schema
-- Single unified table for linear, single-task-per-workflow execution.

CREATE TABLE IF NOT EXISTS workflow_instances (
    id                  UUID         PRIMARY KEY,
    workflow_name       VARCHAR(255) NOT NULL,
    workflow_version    INTEGER      NOT NULL DEFAULT 1,
    status              VARCHAR(32)  NOT NULL,
    current_step        VARCHAR(255) NOT NULL,
    input_payload       JSONB,
    shared_context      JSONB        NOT NULL DEFAULT '{}'::jsonb,
    output_payload      JSONB,
    last_error          TEXT,
    locked_by           VARCHAR(255),
    locked_at           TIMESTAMPTZ,
    locked_until        TIMESTAMPTZ,
    last_heartbeat_at   TIMESTAMPTZ,
    fencing_token       BIGINT       NOT NULL DEFAULT 0,
    attempt_count       INT          NOT NULL DEFAULT 0,
    scheduled_at        TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    completed_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT chk_workflow_instances_status CHECK (
        status IN ('PENDING', 'RUNNING', 'WAITING_ON_HUMAN', 'COMPLETED', 'FAILED', 'DEAD_LETTER', 'CANCELLED')
    ),
    CONSTRAINT chk_workflow_instances_fencing_token CHECK (fencing_token >= 0),
    CONSTRAINT chk_workflow_instances_attempt_count CHECK (attempt_count >= 0)
);

-- Fast SKIP LOCKED polling for ready tasks (matches ORDER BY scheduled_at, created_at)
CREATE INDEX IF NOT EXISTS idx_workflow_instances_poll
    ON workflow_instances (scheduled_at, created_at, workflow_name)
    WHERE status = 'PENDING';

-- Fast expired-lease detection & dead-letter sweeping
CREATE INDEX IF NOT EXISTS idx_workflow_instances_locked_until
    ON workflow_instances (locked_until, workflow_name)
    WHERE status = 'RUNNING';
