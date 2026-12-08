package com.zapflow.autoconfigure;

import javax.sql.DataSource;

import com.zapflow.internal.interfaces.WorkflowClientRepository;
import com.zapflow.internal.interfaces.WorkflowWorkerRepository;
import com.zapflow.internal.persistence.WorkflowInstanceRepository;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.simple.JdbcClient;

@AutoConfiguration(after = {
        DataSourceAutoConfiguration.class,
        DataSourceTransactionManagerAutoConfiguration.class,
        JdbcClientAutoConfiguration.class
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

    @Bean
    @ConditionalOnBean(JdbcClient.class)
    @ConditionalOnMissingBean({WorkflowClientRepository.class, WorkflowWorkerRepository.class})
    public WorkflowInstanceRepository workflowInstanceRepository(JdbcClient jdbcClient) {
        return new WorkflowInstanceRepository(jdbcClient);
    }
}
