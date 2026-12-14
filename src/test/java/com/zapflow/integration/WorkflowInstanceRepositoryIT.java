package com.zapflow.integration;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.zapflow.api.WorkflowStatus;
import com.zapflow.internal.persistence.WorkflowInstanceRecord;
import com.zapflow.internal.persistence.WorkflowInstanceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(classes = WorkflowInstanceRepositoryIT.TestApplication.class)
class WorkflowInstanceRepositoryIT
{

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private WorkflowInstanceRepository repository;

    @BeforeEach
    void cleanTable() {
        jdbcClient.sql("TRUNCATE TABLE workflow_instances").update();
    }

    @Test
    void claimsReadyPendingAndExpiredRunningAndSkipsIneligibleRows() {
        Instant now = Instant.now();

        UUID readyPendingId = insertRow("order-wf", "1.0.0", "PENDING", "step-1",
                "{\"orderId\":1}", "{\"k\":\"v\"}", null, null, 0L, 0, now.minusSeconds(5));
        UUID expiredRunningId = insertRow("order-wf", "1.0.0", "RUNNING", "step-2",
                "{\"orderId\":2}", "{}", "dead-worker", now.minusSeconds(10), 4L, 2, now.minusSeconds(60));

        // Ineligible rows
        UUID futureRetryId = insertRow("order-wf", "1.0.0", "PENDING", "step-1",
                null, "{}", null, null, 1L, 1, now.plusSeconds(120));
        UUID activeRunningId = insertRow("order-wf", "1.0.0", "RUNNING", "step-1",
                null, "{}", "live-worker", now.plusSeconds(60), 2L, 1, now.minusSeconds(60));
        UUID otherWorkflowId = insertRow("billing-wf", "1.0.0", "PENDING", "step-1",
                null, "{}", null, null, 0L, 0, now.minusSeconds(5));
        UUID completedId = insertRow("order-wf", "1.0.0", "COMPLETED", "step-3",
                null, "{}", null, null, 3L, 1, now.minusSeconds(60));

        List<WorkflowInstanceRecord> claimed = repository.claimTasks(
                "worker-a",
                Duration.ofSeconds(30),
                10,
                List.of("order-wf")
        );

        assertThat(claimed)
                .extracting(WorkflowInstanceRecord::id)
                .containsExactlyInAnyOrder(readyPendingId, expiredRunningId);

        WorkflowInstanceRecord pendingClaimed = claimed.stream()
                .filter(r -> r.id().equals(readyPendingId))
                .findFirst()
                .orElseThrow();
        assertThat(pendingClaimed.status()).isEqualTo(WorkflowStatus.RUNNING);
        assertThat(pendingClaimed.lockedBy()).isEqualTo("worker-a");
        assertThat(pendingClaimed.fencingToken()).isEqualTo(1L);
        assertThat(pendingClaimed.attemptCount()).isEqualTo(1);
        assertThat(pendingClaimed.lockedAt()).isNotNull();
        assertThat(pendingClaimed.lockedUntil()).isAfter(pendingClaimed.lockedAt());
        assertThat(pendingClaimed.inputPayload()).contains("orderId");
        assertThat(pendingClaimed.sharedContext()).contains("\"k\"");

        WorkflowInstanceRecord expiredClaimed = claimed.stream()
                .filter(r -> r.id().equals(expiredRunningId))
                .findFirst()
                .orElseThrow();
        assertThat(expiredClaimed.status()).isEqualTo(WorkflowStatus.RUNNING);
        assertThat(expiredClaimed.lockedBy()).isEqualTo("worker-a");
        assertThat(expiredClaimed.fencingToken()).isEqualTo(5L);
        assertThat(expiredClaimed.attemptCount()).isEqualTo(3);

        // Second poll finds nothing else eligible for order-wf
        assertThat(repository.claimTasks("worker-b", Duration.ofSeconds(30), 10, List.of("order-wf")))
                .isEmpty();

        // Untouched ineligible rows keep their original state
        assertThat(fetchStatus(futureRetryId)).isEqualTo("PENDING");
        assertThat(fetchStatus(activeRunningId)).isEqualTo("RUNNING");
        assertThat(fetchStatus(otherWorkflowId)).isEqualTo("PENDING");
        assertThat(fetchStatus(completedId)).isEqualTo("COMPLETED");
    }

    @Test
    void respectsBatchSizeAcrossPendingAndExpiredRunning() {
        Instant now = Instant.now();
        insertRow("order-wf", "1.0.0", "PENDING", "step-1", null, "{}", null, null, 0L, 0, now.minusSeconds(10));
        insertRow("order-wf", "1.0.0", "PENDING", "step-1", null, "{}", null, null, 0L, 0, now.minusSeconds(5));
        insertRow("order-wf", "1.0.0", "RUNNING", "step-1", null, "{}", "w1", now.minusSeconds(10), 1L, 1, now.minusSeconds(20));

        List<WorkflowInstanceRecord> firstBatch = repository.claimTasks(
                "worker-a", Duration.ofSeconds(30), 2, List.of("order-wf"));
        assertThat(firstBatch).hasSize(2);

        List<WorkflowInstanceRecord> secondBatch = repository.claimTasks(
                "worker-b", Duration.ofSeconds(30), 2, List.of("order-wf"));
        assertThat(secondBatch).hasSize(1);
    }

    @Test
    void concurrentPollersSkipLockedAndClaimDisjointRows() throws Exception {
        Instant now = Instant.now();
        int totalRows = 12;
        Set<UUID> inserted = new HashSet<>();
        for (int i = 0; i < totalRows; i++) {
            inserted.add(insertRow(
                    "order-wf",
                    "1.0.0",
                    i % 2 == 0 ? "PENDING" : "RUNNING",
                    "step-1",
                    null,
                    "{}",
                    i % 2 == 0 ? null : "old-worker",
                    i % 2 == 0 ? null : now.minusSeconds(15),
                    0L,
                    0,
                    now.minusSeconds(10 + i)
            ));
        }

        int workers = 4;
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch go = new CountDownLatch(1);
        List<UUID> allClaimed = new ArrayList<>();

        try (ExecutorService pool = Executors.newFixedThreadPool(workers)) {
            List<Callable<List<WorkflowInstanceRecord>>> tasks = new ArrayList<>();
            for (int w = 0; w < workers; w++) {
                String workerId = "worker-" + w;
                tasks.add(() -> {
                    ready.countDown();
                    go.await();
                    return repository.claimTasks(workerId, Duration.ofSeconds(30), 3, List.of("order-wf"));
                });
            }

            List<Future<List<WorkflowInstanceRecord>>> futures = new ArrayList<>();
            for (Callable<List<WorkflowInstanceRecord>> task : tasks) {
                futures.add(pool.submit(task));
            }
            ready.await();
            go.countDown();

            for (Future<List<WorkflowInstanceRecord>> future : futures) {
                for (WorkflowInstanceRecord rec : future.get()) {
                    allClaimed.add(rec.id());
                }
            }
        }

        assertThat(allClaimed).hasSize(totalRows);
        assertThat(new HashSet<>(allClaimed)).containsExactlyInAnyOrderElementsOf(inserted);
    }

    private UUID insertRow(
            String workflowName,
            String workflowVersion,
            String status,
            String currentStep,
            String inputPayload,
            String sharedContext,
            String lockedBy,
            Instant lockedUntil,
            long fencingToken,
            int attemptCount,
            Instant scheduledAt) {
        UUID id = UUID.randomUUID();
        jdbcClient.sql("""
                INSERT INTO workflow_instances (
                    id, workflow_name, workflow_version, status, current_step,
                    input_payload, shared_context, locked_by, locked_until,
                    fencing_token, attempt_count, scheduled_at
                )
                VALUES (
                    :id, :workflowName, :workflowVersion, :status, :currentStep,
                    CAST(:inputPayload AS jsonb), CAST(:sharedContext AS jsonb), :lockedBy, :lockedUntil,
                    :fencingToken, :attemptCount, :scheduledAt
                )
                """)
                .param("id", id)
                .param("workflowName", workflowName)
                .param("workflowVersion", workflowVersion)
                .param("status", status)
                .param("currentStep", currentStep)
                .param("inputPayload", inputPayload)
                .param("sharedContext", sharedContext)
                .param("lockedBy", lockedBy)
                .param("lockedUntil", toOffset(lockedUntil))
                .param("fencingToken", fencingToken)
                .param("attemptCount", attemptCount)
                .param("scheduledAt", toOffset(scheduledAt))
                .update();
        return id;
    }

    private String fetchStatus(UUID id) {
        return jdbcClient.sql("SELECT status FROM workflow_instances WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? OffsetDateTime.ofInstant(instant, ZoneOffset.UTC) : null;
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
