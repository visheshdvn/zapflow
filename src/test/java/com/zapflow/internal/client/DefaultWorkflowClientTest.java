package com.zapflow.internal.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.zapflow.api.exception.PayloadSerializationException;
import com.zapflow.internal.execution.JsonPayloadCodec;
import com.zapflow.internal.interfaces.WorkflowClientRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DefaultWorkflowClientTest {

    private final JsonPayloadCodec codec = new JsonPayloadCodec(JsonMapper.builder().build());
    private final WorkflowClientRepository repository = Mockito.mock(WorkflowClientRepository.class);
    private final DefaultWorkflowClient client = new DefaultWorkflowClient(codec, repository);

    @Test
    void rejectsNullConstructorDependencies() {
        assertThatThrownBy(() -> new DefaultWorkflowClient(null, repository))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new DefaultWorkflowClient(codec, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void rejectsNullOrBlankWorkflowName() {
        assertThatThrownBy(() -> client.startWorkflow(null, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.startWorkflow("", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.startWorkflow("   ", Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsNullOrBlankContextKeysBeforeInserting() {
        Map<String, Object> nullKeyMap = new HashMap<>();
        nullKeyMap.put(null, "value");

        assertThatThrownBy(() -> client.startWorkflow("order-flow", nullKeyMap))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.startWorkflow("order-flow", Map.of("  ", "value")))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void throwsPayloadSerializationExceptionForUnserializableValue() {
        Object unserializable = new Object() {
            @SuppressWarnings("unused")
            public String getBroken() {
                throw new IllegalStateException("boom");
            }
        };

        assertThatThrownBy(() -> client.startWorkflow("order-flow", Map.of("bad", unserializable)))
                .isInstanceOf(PayloadSerializationException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void serializesInitialContextAndInsertsWorkflow() {
        UUID expectedId = UUID.randomUUID();
        when(repository.insert(eq("order-flow"), anyString(), anyString(), eq("{\"orderId\":42}")))
                .thenReturn(expectedId);

        UUID id = client.startWorkflow("order-flow", Map.of("orderId", 42));

        assertThat(id).isEqualTo(expectedId);
        verify(repository).insert("order-flow", "0.0.1", "FIRST_STEP", "{\"orderId\":42}");
    }

    @Test
    void handlesNullAndEmptyInitialContext() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        when(repository.insert(eq("order-flow"), anyString(), anyString(), eq("{}")))
                .thenReturn(firstId, secondId);

        assertThat(client.startWorkflow("order-flow", null)).isEqualTo(firstId);
        assertThat(client.startWorkflow("order-flow", Map.of())).isEqualTo(secondId);
    }
}
