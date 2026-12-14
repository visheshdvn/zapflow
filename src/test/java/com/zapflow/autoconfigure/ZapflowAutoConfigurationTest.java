package com.zapflow.autoconfigure;

import javax.sql.DataSource;

import com.zapflow.api.WorkflowClient;
import com.zapflow.internal.execution.JsonPayloadCodec;
import com.zapflow.internal.interfaces.WorkflowClientRepository;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class ZapflowAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ZapflowAutoConfiguration.class));

    @Test
    void skipsInitializationWhenNoDataSourcePresent() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(ZapflowSchemaInitializer.class);
            assertThat(context).doesNotHaveBean(JsonPayloadCodec.class);
            assertThat(context).doesNotHaveBean(WorkflowClient.class);
        });
    }

    @Test
    void skipsInitializationWhenDisabledByProperty() {
        DataSource mockDataSource = Mockito.mock(DataSource.class);

        contextRunner
                .withBean(DataSource.class, () -> mockDataSource)
                .withPropertyValues("zapflow.schema.initialize=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(ZapflowProperties.class);
                    assertThat(context).doesNotHaveBean(ZapflowSchemaInitializer.class);
                    assertThat(context).hasSingleBean(JsonPayloadCodec.class);
                    assertThat(context).doesNotHaveBean(WorkflowClient.class);
                });
    }

    @Test
    void registersJsonPayloadCodecUsingApplicationJsonMapper() {
        DataSource mockDataSource = Mockito.mock(DataSource.class);

        contextRunner
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .withBean(DataSource.class, () -> mockDataSource)
                .withPropertyValues("zapflow.schema.initialize=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(JsonMapper.class);
                    assertThat(context).hasSingleBean(JsonPayloadCodec.class);
                });
    }

    @Test
    void backsOffWhenCustomJsonPayloadCodecIsProvided() {
        DataSource mockDataSource = Mockito.mock(DataSource.class);
        JsonPayloadCodec customCodec = new JsonPayloadCodec(JsonMapper.builder().build());

        contextRunner
                .withBean(DataSource.class, () -> mockDataSource)
                .withBean(JsonPayloadCodec.class, () -> customCodec)
                .withPropertyValues("zapflow.schema.initialize=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(JsonPayloadCodec.class);
                    assertThat(context.getBean(JsonPayloadCodec.class)).isSameAs(customCodec);
                });
    }

    @Test
    void registersWorkflowClientWhenRepositoryIsPresentAndBacksOffOnCustomBean() {
        DataSource mockDataSource = Mockito.mock(DataSource.class);
        WorkflowClientRepository mockRepo = Mockito.mock(WorkflowClientRepository.class);

        contextRunner
                .withBean(DataSource.class, () -> mockDataSource)
                .withBean(WorkflowClientRepository.class, () -> mockRepo)
                .withPropertyValues("zapflow.schema.initialize=false")
                .run(context -> assertThat(context).hasSingleBean(WorkflowClient.class));

        WorkflowClient customClient = Mockito.mock(WorkflowClient.class);
        contextRunner
                .withBean(DataSource.class, () -> mockDataSource)
                .withBean(WorkflowClientRepository.class, () -> mockRepo)
                .withBean(WorkflowClient.class, () -> customClient)
                .withPropertyValues("zapflow.schema.initialize=false")
                .run(context -> {
                    assertThat(context).hasSingleBean(WorkflowClient.class);
                    assertThat(context.getBean(WorkflowClient.class)).isSameAs(customClient);
                });
    }
}
