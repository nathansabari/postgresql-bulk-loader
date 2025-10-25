package com.bulkloader.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

public class DatabaseConfig {
    private static final Logger logger = LoggerFactory.getLogger(DatabaseConfig.class);
    private final HikariDataSource dataSource;

    public DatabaseConfig(AppConfig config) {
        HikariConfig hikariConfig = new HikariConfig();
        
        hikariConfig.setJdbcUrl(config.getDbUrl());
        hikariConfig.setUsername(config.getDbUsername());
        hikariConfig.setPassword(config.getDbPassword());
        
        hikariConfig.setMaximumPoolSize(config.getHikariMaxPoolSize());
        hikariConfig.setMinimumIdle(config.getHikariMinIdle());
        hikariConfig.setConnectionTimeout(config.getHikariConnectionTimeout());
        hikariConfig.setIdleTimeout(config.getHikariIdleTimeout());
        hikariConfig.setMaxLifetime(config.getHikariMaxLifetime());
        
        hikariConfig.addDataSourceProperty("cachePrepStmts", "true");
        hikariConfig.addDataSourceProperty("prepStmtCacheSize", "250");
        hikariConfig.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        hikariConfig.addDataSourceProperty("useServerPrepStmts", "true");
        hikariConfig.addDataSourceProperty("reWriteBatchedInserts", "true");
        
        hikariConfig.setPoolName("BulkLoaderPool");
        hikariConfig.setAutoCommit(false);
        
        this.dataSource = new HikariDataSource(hikariConfig);
        logger.info("HikariCP connection pool initialized with max pool size: {}", 
                    config.getHikariMaxPoolSize());
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public DataSource getDataSource() {
        return dataSource;
    }

    public void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            logger.info("HikariCP connection pool closed");
        }
    }

    public void logPoolStats() {
        logger.info("Connection Pool Stats - Active: {}, Idle: {}, Waiting: {}, Total: {}",
                dataSource.getHikariPoolMXBean().getActiveConnections(),
                dataSource.getHikariPoolMXBean().getIdleConnections(),
                dataSource.getHikariPoolMXBean().getThreadsAwaitingConnection(),
                dataSource.getHikariPoolMXBean().getTotalConnections());
    }
}
