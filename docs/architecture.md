+---------------------------------------------------------------------------------------+
|                         HOST SPRING BOOT APPLICATION (JVM)                            |
|                                                                                       |
|  +-------------------------------------+     +-------------------------------------+  |
|  |     Application Controllers /       |     |     User Workflow Spring Beans      |  |
|  |         Business Services           |     | (@WorkflowDefinition/@WorkflowStep) |  |
|  +------------------+------------------+     +------------------+------------------+  |
|                     | (2) @Transactional                        ^ (1) Startup Scan    |
|                     |     startWorkflow()                       |     & Bean Index    |
|                     v                                           |                     |
|  +-------------------------------------+     +------------------+------------------+  |
|  |     1. PUBLIC API & CONTRACTS       |     |       2. REGISTRY & DISCOVERY       |  |
|  |  - WorkflowClient                   |     |  - WorkflowBeanScanner              |  |
|  |  - @WorkflowDefinition              |     |  - WorkflowRegistry (In-Memory Map) |  |
|  |  - @WorkflowStep                    |     |  - StepMetadata & MethodInvoker     |  |
|  +------------------+------------------+     +------------------+------------------+  |
|                     | (3) Enqueue Instance                      ^ (6) Lookup Invoker  |
|                     |     & Step 1 Task                         |     & Retry Policy  |
|                     |                                           |                     |
|  +------------------+-------------------------------------------+------------------+  |
|  |                         3. EXECUTION & CONCURRENCY                              |  |
|  |  +-------------------------------+       +-----------------------------------+  |  |
|  |  |    WorkflowExecutionEngine    |------>|   Virtual Thread Pool (Java 21+)  |  |  |
|  |  |   (Scheduled Poller Loop)     |       |  - JsonPayloadCodec (JSONB)       |  |  |
|  |  +---------------+---------------+       |  - Step Runner & Context Hydrator |  |  |
|  |                  |                       |  - FailureRecoveryHandler         |  |  |
|  |                  |                       +----+-------------+-------------+----+|  |
|  +------------------+----------------------------+-------------+-------------+-----+  |
|                     | (4) Poll                     | (5) Lease   | (8) Commit /       |
|                     |     SKIP LOCKED              |     Track   |     Retry Outbox   |
|                     v                              v             v                    |
|  +-------------------------------------+     +-------------------------------------+  |
|  |      4. PERSISTENCE & LOCKING       |     |      5. RESILIENCE & LIFECYCLE      |  |
|  |  - WorkflowTaskWorkerService        |     |  - WorkerHeartbeatManager (10s)     |  |
|  |  - TransactionalOutboxRepository    |     |  - ZombieTaskTerminator (Interrupt) |  |
|  |  - Spring JdbcClient                |     |  - GracefulShutdownLifecycle        |  |
|  |                                     |     |  - DeadLetterSweeper (@Scheduled)   |  |
|  +------------------+------------------+     +------------------+------------------+  |
|                     | (9) Short 2-3ms Txns                      | (10) Batch Heartbeat|
|                     |     & Outbox Writes                       |      & Lock Release |
|  +------------------+-------------------------------------------+------------------+  |
|  |                    6. OBSERVABILITY & AUTO-CONFIGURATION                        |  |
|  |  - ZapflowAutoConfiguration   |  - ZapflowAdminController (/zapflow/api/**)     |  |
|  |  - Embedded React Dashboard (Inspect JSONB State, Replay, Human Approvals)      |  |
|  +----------------------------------------+----------------------------------------+  |
+-------------------------------------------|-------------------------------------------+
| (11) Admin Queries & State Mutations
v
+---------------------------------------------------------------------------------------+
|                                 POSTGRESQL DATABASE                                   |
|  +-------------------------------------+     +-------------------------------------+  |
|  |         workflow_instances          |     |           workflow_tasks            |  |
|  |  - id, workflow_name, status        |     |  - id, instance_id, step_name       |  |
|  |  - shared_context (JSONB)           |     |  - status, input_payload (JSONB)    |  |
|  |  - created_at, updated_at           |     |  - output_payload (JSONB)           |  |
|  +-------------------------------------+     |  - locked_by, locked_until          |  |
|                                              |  - fencing_token, attempt           |  |
|                                              +-------------------------------------+  |
+---------------------------------------------------------------------------------------+