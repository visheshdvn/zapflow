package com.zapflow.autoconfigure;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.util.Assert;

public class ZapflowSchemaInitializer implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ZapflowSchemaInitializer.class);

    private final DataSource dataSource;
    private final ResourceLoader resourceLoader;
    private final String schemaLocation;

    public ZapflowSchemaInitializer(
            DataSource dataSource,
            ResourceLoader resourceLoader,
            String schemaLocation) {
        this.dataSource = dataSource;
        this.resourceLoader = resourceLoader;
        this.schemaLocation = schemaLocation;
    }

    @Override
    public void afterPropertiesSet() {
        Resource resource = resourceLoader.getResource(schemaLocation);
        Assert.state(resource.exists(), () -> "ZapFlow schema script not found at: " + schemaLocation);

        log.info("Initializing ZapFlow database schema from {}", schemaLocation);
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(resource);
        populator.setContinueOnError(false);
        DatabasePopulatorUtils.execute(populator, dataSource);
    }
}
