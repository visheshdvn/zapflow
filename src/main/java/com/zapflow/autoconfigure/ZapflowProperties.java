package com.zapflow.api.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "zapflow")
public class ZapflowProperties {

    private final Schema schema = new Schema();

    public Schema getSchema() {
        return schema;
    }

    public static class Schema {

        /**
         * Whether ZapFlow should automatically execute its schema script on startup.
         */
        private boolean initialize = true;

        /**
         * Resource location of the ZapFlow DDL schema script.
         */
        private String location = "classpath:zapflow/schema.sql";

        public boolean isInitialize() {
            return initialize;
        }

        public void setInitialize(boolean initialize) {
            this.initialize = initialize;
        }

        public String getLocation() {
            return location;
        }

        public void setLocation(String location) {
            this.location = location;
        }
    }
}
