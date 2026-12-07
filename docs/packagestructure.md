# Zapflow V1 — Package Structure

Single-table (`workflow_instances`), text/JSONB-only architecture for Spring Boot 4.x and Java 21+.

```text
zapflow/
├── pom.xml                                        # Maven library build (Spring Boot 4.2.0 BOM, JDBC, Jackson 3, Testcontainers)
├── AGENTS.md                                      # Repo-root operational guide for coding agents (build/test commands & boundaries)
└── src/
    ├── main/
    │   ├── java/com/zapflow/
    │   │   ├── api/                               # PUBLIC CONTRACT (SemVer-stable; zero imports from internal.*, JDBC, or Jackson)
    │   │   │   ├── annotation/
    │   │   │   │   ├── WorkflowDefinition.java    # Marks a Spring bean as a durable workflow and assigns its unique workflowName
    │   │   │   │   └── WorkflowStep.java          # Declares step order, name, retry policy (maxAttempts/backoff), and alwaysExecute
    │   │   │   ├── exception/
    │   │   │   │   ├── ZapflowException.java      # Base unchecked runtime exception for all Zapflow library errors
    │   │   │   │   ├── WorkflowNotFoundException.java          # Thrown when a workflowName or instance ID cannot be found
    │   │   │   │   └── InvalidWorkflowDefinitionException.java # Thrown fail-fast at startup on invalid step signatures/orders/types
    │   │   │   ├── WorkflowClient.java            # Public facade to startWorkflow, cancelWorkflow, signalWorkflow, and query status
    │   │   │   ├── WorkflowContext.java           # Per-instance state handle (get/put shared state, getStepOutput, isCancelled)
    │   │   │   └── WorkflowStatus.java            # Lifecycle enum: PENDING, RUNNING, WAITING_ON_HUMAN, COMPLETED, DEAD_LETTER, CANCELLED
    │   │   │
    │   │   ├── autoconfigure/                     # SPRING BOOT STARTER WIRING (reuses host DataSource, JdbcClient, JsonMapper)
    │   │   │   ├── ZapflowAutoConfiguration.java  # Registers all internal engine beans via @Bean + @ConditionalOnMissingBean
    │   │   │   ├── ZapflowProperties.java         # @ConfigurationProperties("zapflow") for poll rate, lease TTL, concurrency, etc.
    │   │   │   └── ZapflowSchemaInitializer.java  # Optional startup runner that executes schema-postgres.sql when enabled
    │   │   │
    │   │   └── internal/                          # ENGINE INTERNALS (wired via @Bean in AutoConfiguration; never use @Component)
    │   │       ├── client/
    │   │       │   ├── DefaultWorkflowClient.java # Implements WorkflowClient; validates/serializes input & joins caller @Transactional
    │   │       │   └── DefaultWorkflowContext.java# Buffers ctx.put() writes until commit; exposes prior step outputs & isCancelled()
    │   │       │
    │   │       ├── registry/
    │   │       │   ├── WorkflowBeanScanner.java   # SmartInitializingSingleton; scans @WorkflowDefinition beans & unwraps AOP proxies
    │   │       │   ├── WorkflowRegistry.java      # O(1) StepKey -> RegisteredStep map & registered workflow names for SQL filtering
    │   │       │   ├── StepKey.java               # Immutable record(workflowName, stepName) routing key from DB row to Java method
    │   │       │   ├── RegisteredStep.java        # Holds Spring bean proxy, target Method, arg bindings, retryPolicy, nextStepName
    │   │       │   ├── StepRetryPolicy.java       # Value record holding maxAttempts, retryDelaySeconds, and backoffMultiplier
    │   │       │   └── WorkflowDefinitionValidator.java # Boot-time checks for duplicate orders, arg shapes, and step-to-step type piping
    │   │       │
    │   │       ├── persistence/                   # SINGLE PERSISTENCE BOUNDARY (only package touching JdbcClient / SQL)
    │   │       │   ├── WorkflowInstanceRepository.java # Unified SQL layer over workflow_instances (insert, claimNext SKIP LOCKED, renewLeases, checkpointStep, markCompleted, rescheduleRetry, markDeadLetter, cancel, releaseLeases)
    │   │       │   ├── WorkflowInstanceRecord.java     # Immutable Java record projecting a row from workflow_instances
    │   │       │   └── StaleFencingTokenException.java # Thrown when a fenced worker update matches 0 rows, aborting zombie writes
    │   │       │
    │   │       ├── execution/
    │   │       │   ├── WorkflowTaskPoller.java    # Scheduled dispatcher; checks executor capacity, claims via SKIP LOCKED, hands off
    │   │       │   ├── WorkflowTaskExecutor.java  # Bounded Virtual Thread runner; manages heartbeat, step invocation, and recovery
    │   │       │   ├── StepArgumentResolver.java  # Builds Method args by deserializing JSONB payload and/or injecting WorkflowContext
    │   │       │   ├── JsonPayloadCodec.java      # Thin Jackson 3 (JsonMapper) wrapper for JSONB serialization/deserialization
    │   │       │   └── FailureRecoveryHandler.java# Computes exponential backoff retries or routes exhausted tasks to alwaysExecute/DEAD_LETTER
    │   │       │
    │   │       └── resilience/
    │   │           ├── WorkerIdProvider.java      # Generates a stable pod/JVM identifier (hostname + UUID) stored in locked_by
    │   │           ├── ActiveTaskHandle.java      # Tracks running taskId, fencingToken, virtual Thread, lockedUntil, zombieTerminated flag
    │   │           ├── WorkerHeartbeatManager.java# ConcurrentHashMap of active tasks + 10s multiplexed batch renewLeases() query
    │   │           ├── ZombieTaskTerminator.java  # Race-safe activeTasks.remove + markZombieTerminated + Thread.interrupt()
    │   │           ├── GracefulShutdownLifecycle.java # SmartLifecycle: stops poller on SIGTERM, drains tasks, releases leases cleanly
    │   │           └── DeadLetterSweeper.java     # Periodic safety-net job moving stalled rows (attempt >= max_attempts) to DEAD_LETTER
    │   │
    │   └── resources/
    │       ├── META-INF/spring/
    │       │   └── org.springframework.boot.autoconfigure.AutoConfiguration.imports # Registers ZapflowAutoConfiguration
    │       └── zapflow/
    │           └── schema-postgres.sql            # Idempotent DDL for workflow_instances table and SKIP LOCKED partial indexes
    │
    └── test/
        ├── java/com/zapflow/
        │   ├── TestZapflowApplication.java        # Minimal @SpringBootApplication harness to boot auto-configuration in tests
        │   ├── support/
        │   │   └── PostgresTestContainerConfig.java # Shared PostgreSQL Testcontainers (@ServiceConnection) setup
        │   ├── internal/                          # Fast unit tests (*Test.java -> Surefire) for registry, backoff, and terminator
        │   └── integration/                       # Real Postgres integration tests (*IT.java -> Failsafe)
        │       ├── WorkflowLifecycleIT.java       # End-to-end multi-step piping, WorkflowContext persistence, and alwaysExecute
        │       ├── ConcurrentSkippingIT.java      # Multi-worker SKIP LOCKED contention and zero-duplicate-claim verification
        │       └── ZombieFencingIT.java           # Expired lease theft, StaleFencingTokenException rollback, and thread interrupt
        └── resources/
            └── application-test.properties        # Test-scoped Zapflow properties (fast poll/heartbeat intervals)
```

## Package Boundary Rules

* **`com.zapflow.api`** must never import from `internal`, `autoconfigure`, `JdbcClient`, or Jackson.
* **`com.zapflow.internal.persistence`** is the only package allowed to execute SQL or import `JdbcClient`.
* **`com.zapflow.internal.*`** classes must not use `@Component` or `@Service`; wire all beans explicitly in `ZapflowAutoConfiguration`.