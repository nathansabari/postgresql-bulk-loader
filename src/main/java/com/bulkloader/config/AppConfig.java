package com.bulkloader.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class AppConfig {
    private final Properties properties;

    public AppConfig(String configFile) {
        properties = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(configFile)) {
            if (input == null) {
                throw new RuntimeException("Unable to find " + configFile);
            }
            properties.load(input);
        } catch (IOException ex) {
            throw new RuntimeException("Error loading configuration", ex);
        }
    }

    public String getDbUrl() {
        return properties.getProperty("db.url");
    }

    public String getDbUsername() {
        return properties.getProperty("db.username");
    }

    public String getDbPassword() {
        return properties.getProperty("db.password");
    }

    public String getSourceSchema() {
        return properties.getProperty("db.schema.source");
    }

    public String getTargetSchema() {
        return properties.getProperty("db.schema.target");
    }

    public int getHikariMaxPoolSize() {
        return Integer.parseInt(properties.getProperty("hikari.maximumPoolSize", "40"));
    }

    public int getHikariMinIdle() {
        return Integer.parseInt(properties.getProperty("hikari.minimumIdle", "10"));
    }

    public long getHikariConnectionTimeout() {
        return Long.parseLong(properties.getProperty("hikari.connectionTimeout", "30000"));
    }

    public long getHikariIdleTimeout() {
        return Long.parseLong(properties.getProperty("hikari.idleTimeout", "600000"));
    }

    public long getHikariMaxLifetime() {
        return Long.parseLong(properties.getProperty("hikari.maxLifetime", "1800000"));
    }

    public int getBatchSize() {
        return Integer.parseInt(properties.getProperty("batch.size", "1000"));
    }

    public int getChunkSize() {
        return Integer.parseInt(properties.getProperty("batch.chunkSize", "10000"));
    }

    public int getMaxVirtualThreads() {
        return Integer.parseInt(properties.getProperty("batch.virtualThreads.max", "500"));
    }

    public String getParentTable() {
        return properties.getProperty("table.parent");
    }

    public String getChildTable1() {
        return properties.getProperty("table.child1");
    }

    public String getChildTable2() {
        return properties.getProperty("table.child2");
    }

    public String getChildTable3() {
        return properties.getProperty("table.child3");
    }

    public String getChildTable4() {
        return properties.getProperty("table.child4");
    }

    public String getChildTable5() {
        return properties.getProperty("table.child5");
    }

    public int getLogProgressEvery() {
        return Integer.parseInt(properties.getProperty("performance.logProgressEvery", "10000"));
    }

    public int getCommitEveryBatch() {
        return Integer.parseInt(properties.getProperty("performance.commitEveryBatch", "10"));
    }

    public String getProperty(String key) {
        return properties.getProperty(key);
    }

    public String getProperty(String key, String defaultValue) {
        return properties.getProperty(key, defaultValue);
    }
}
