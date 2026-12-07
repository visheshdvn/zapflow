## Source of Truth Docs
Before making architectural or structural changes, read and strictly follow:
- `docs/architecture.md` — System design, single-table (`workflow_instances`) lifecycle, leasing, heartbeats, and fencing token rules.
- `docs/packagestructure.md` — Exact package layout (`com.zapflow.api`, `com.zapflow.internal`, `com.zapflow.autoconfigure`) and class responsibilities.

## Build & Verification Commands
- Unit tests (`*Test.java`): `mvn test`
- Full build + Postgres Testcontainers (`*IT.java`): `mvn verify`
- Compile check: `mvn test-compile`

## Hard Boundaries
- `com.zapflow.api` must have zero dependencies on `internal.*`, `JdbcClient`, or Jackson.
- Never use `@Component` or `@Service` inside `com.zapflow.internal`; wire all internal beans explicitly in `ZapflowAutoConfiguration`.
- `WorkflowInstanceRepository` is the only class allowed to touch `JdbcClient` or SQL.
- Always run `mvn test` (and `mvn verify` when touching persistence/SQL) before finishing a task.