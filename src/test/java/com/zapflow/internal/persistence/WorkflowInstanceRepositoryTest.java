package com.zapflow.internal.persistence;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

class WorkflowInstanceRepositoryTest
{

    private final JdbcClient jdbcClient = Mockito.mock(JdbcClient.class);
    private final WorkflowInstanceRepository repository = new WorkflowInstanceRepository(jdbcClient);

    @Test
    void returnsEmptyWithoutQueryingWhenWorkflowNamesIsEmptyOrNull() {
        assertThat(repository.claimTasks("worker-1", Duration.ofSeconds(30), 10, List.of())).isEmpty();
        assertThat(repository.claimTasks("worker-1", Duration.ofSeconds(30), 10, null)).isEmpty();
        verifyNoInteractions(jdbcClient);
    }

    @Test
    void validatesArguments() {
        assertThatThrownBy(() -> repository.claimTasks(" ", Duration.ofSeconds(30), 10, List.of("wf")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.claimTasks("worker-1", Duration.ZERO, 10, List.of("wf")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.claimTasks("worker-1", Duration.ofSeconds(-5), 10, List.of("wf")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repository.claimTasks("worker-1", Duration.ofSeconds(30), 0, List.of("wf")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(jdbcClient);
    }
}
