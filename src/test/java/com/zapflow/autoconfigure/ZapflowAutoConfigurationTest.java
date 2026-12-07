package com.zapflow.autoconfigure;

import javax.sql.DataSource;

import com.zapflow.persistence.ZapflowSchemaInitializer;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ZapflowAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ZapflowAutoConfiguration.class));

    @Test
    void skipsInitializationWhenNoDataSourcePresent() {
        contextRunner.run(context ->
                assertThat(context).doesNotHaveBean(ZapflowSchemaInitializer.class)
        );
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
                });
    }
}
