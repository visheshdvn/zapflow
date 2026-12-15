package com.zapflow.autoconfigure;

import javax.sql.DataSource;

import com.zapflow.api.WorkflowClient;
import com.zapflow.internal.client.DefaultWorkflowClient;
import com.zapflow.internal.execution.JsonPayloadCodec;
import com.zapflow.internal.interfaces.WorkflowClientRepository;
import com.zapflow.internal.interfaces.WorkflowWorkerRepository;
import com.zapflow.internal.persistence.WorkflowInstanceRepository;
import com.zapflow.internal.registry.WorkflowBeanScanner;
import com.zapflow.internal.registry.WorkflowDefinitionValidator;
import com.zapflow.internal.registry.WorkflowRegistry;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(after = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        JdbcClientAutoConfiguration.class,
        JacksonAutoConfiguration.class
})
@ConditionalOnBean(DataSource.class)
@EnableConfigurationProperties(ZapflowProperties.class)
public class ZapflowAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "zapflow.schema", name = "initialize", havingValue = "true", matchIfMissing = true)
    public ZapflowSchemaInitializer zapflowSchemaInitializer(
            DataSource dataSource,
            ResourceLoader resourceLoader,
            ZapflowProperties properties) {
        return new ZapflowSchemaInitializer(
                dataSource,
                resourceLoader,
                properties.getSchema().getLocation()
        );
    }

    // TODO: Avoid backing off both interfaces when only one of WorkflowClientRepository or WorkflowWorkerRepository is overridden.
    @Bean
    @ConditionalOnBean(JdbcClient.class)
    @ConditionalOnMissingBean({WorkflowClientRepository.class, WorkflowWorkerRepository.class})
    public WorkflowInstanceRepository workflowInstanceRepository(JdbcClient jdbcClient) {
        return new WorkflowInstanceRepository(jdbcClient);
    }

    @Bean
    @ConditionalOnMissingBean
    public JsonPayloadCodec jsonPayloadCodec(ObjectProvider<JsonMapper> jsonMapperProvider) {
        JsonMapper jsonMapper = jsonMapperProvider.getIfAvailable(
                () -> JsonMapper.builder().findAndAddModules().build());
        return new JsonPayloadCodec(jsonMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public WorkflowRegistry workflowRegistry() {
        return new WorkflowRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public WorkflowDefinitionValidator workflowDefinitionValidator() {
        return new WorkflowDefinitionValidator();
    }

    @Bean
    @ConditionalOnMissingBean
    public WorkflowBeanScanner workflowBeanScanner(
            ListableBeanFactory beanFactory,
            WorkflowDefinitionValidator validator,
            WorkflowRegistry registry
    ) {
        return new WorkflowBeanScanner(beanFactory, validator, registry);
    }

    @Bean
    @ConditionalOnBean(WorkflowClientRepository.class)
    @ConditionalOnMissingBean(WorkflowClient.class)
    public WorkflowClient workflowClient(
            JsonPayloadCodec jsonPayloadCodec,
            WorkflowClientRepository workflowClientRepository,
            WorkflowRegistry workflowRegistry
    ) {
        return new DefaultWorkflowClient(jsonPayloadCodec, workflowClientRepository, workflowRegistry);
    }
}
