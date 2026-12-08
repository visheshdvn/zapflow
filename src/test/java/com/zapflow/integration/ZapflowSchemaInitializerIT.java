package com.zapflow.integration;

import java.util.List;

import com.zapflow.autoconfigure.ZapflowSchemaInitializer;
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
@SpringBootTest(classes = ZapflowSchemaInitializerIT.TestApplication.class)
class ZapflowSchemaInitializerIT {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ZapflowSchemaInitializer schemaInitializer;

    @Test
    void createsWorkflowInstancesTableAndIndexesOnStartup() {
        List<String> columns = jdbcClient.sql("""
                SELECT column_name
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name = 'workflow_instances'
                ORDER BY ordinal_position
                """)
                .query(String.class)
                .list();

        assertThat(columns).containsExactly(
                "id",
                "workflow_name",
                "workflow_version",
                "status",
                "current_step",
                "input_payload",
                "shared_context",
                "output_payload",
                "last_error",
                "locked_by",
                "locked_at",
                "locked_until",
                "last_heartbeat_at",
                "fencing_token",
                "attempt_count",
                "scheduled_at",
                "completed_at",
                "created_at",
                "updated_at"
        );

        List<String> indexes = jdbcClient.sql("""
                SELECT indexname
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND tablename = 'workflow_instances'
                """)
                .query(String.class)
                .list();

        assertThat(indexes).contains(
                "idx_workflow_instances_poll",
                "idx_workflow_instances_locked_until"
        );

        // Verify idempotency when executed again
        schemaInitializer.afterPropertiesSet();
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
