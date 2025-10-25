package com.bulkloader;

import com.bulkloader.cleanup.DataCleanup;
import com.bulkloader.config.AppConfig;
import com.bulkloader.config.DatabaseConfig;
import com.bulkloader.model.ParentRecord;
import com.bulkloader.processor.ChildTableProcessor;
import com.bulkloader.processor.ParentTableProcessor;
import com.bulkloader.util.PerformanceMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class BulkDataLoader {
    private static final Logger logger = LoggerFactory.getLogger(BulkDataLoader.class);
    
    private static final String CONFIG_FILE = "application.properties";
    
    public static void main(String[] args) {
        logger.info("=================================================================");
        logger.info("BULK DATA LOADER - STARTING");
        logger.info("=================================================================");
        logger.info("JDK Version: {}", System.getProperty("java.version"));
        logger.info("Available Processors: {}", Runtime.getRuntime().availableProcessors());
        
        AppConfig config = null;
        DatabaseConfig dbConfig = null;
        PerformanceMetrics metrics = new PerformanceMetrics();
        
        try {
            config = new AppConfig(CONFIG_FILE);
            logger.info("Configuration loaded successfully");
            
            dbConfig = new DatabaseConfig(config);
            logger.info("Database connection pool initialized");
            
            boolean cleanupAfterLoad = getBooleanArg(args, "--cleanup", true);
            boolean skipLoad = getBooleanArg(args, "--cleanup-only", false);
            
            if (!skipLoad) {
                executeDataLoad(config, dbConfig, metrics);
            } else {
                logger.info("Skipping data load (cleanup-only mode)");
            }
            
            if (cleanupAfterLoad) {
                executeCleanup(config, dbConfig);
            } else {
                logger.info("Skipping cleanup (--no-cleanup flag detected)");
            }
            
            logger.info("=================================================================");
            logger.info("BULK DATA LOADER - COMPLETED SUCCESSFULLY");
            logger.info("=================================================================");
            System.exit(0);
            
        } catch (Exception e) {
            logger.error("=================================================================");
            logger.error("BULK DATA LOADER - FAILED");
            logger.error("=================================================================");
            logger.error("Fatal error during execution: {}", e.getMessage(), e);
            System.exit(1);
            
        } finally {
            if (dbConfig != null) {
                dbConfig.close();
            }
        }
    }

    private static void executeDataLoad(AppConfig config, DatabaseConfig dbConfig, PerformanceMetrics metrics) {
        try {
            logger.info("-----------------------------------------------------------------");
            logger.info("PHASE 1: LOADING DATA");
            logger.info("-----------------------------------------------------------------");
            logger.info("Batch Size: {}", config.getBatchSize());
            logger.info("Chunk Size: {}", config.getChunkSize());
            logger.info("Max Virtual Threads: {}", config.getMaxVirtualThreads());
            logger.info("Source Schema: {}", config.getSourceSchema());
            logger.info("Target Schema: {}", config.getTargetSchema());
            logger.info("-----------------------------------------------------------------");
            
            metrics.start();
            
            ParentTableProcessor parentProcessor = new ParentTableProcessor(config, dbConfig, metrics);
            List<ParentRecord> parentRecords = parentProcessor.loadAndInsertParentRecords();
            
            logger.info("Parent records loaded: {}", parentRecords.size());
            dbConfig.logPoolStats();
            
            ChildTableProcessor childProcessor = new ChildTableProcessor(config, dbConfig, metrics);
            childProcessor.loadAndInsertChildRecords(parentRecords);
            
            logger.info("Child records loaded successfully");
            dbConfig.logPoolStats();
            
            metrics.end();
            metrics.logFinalStats();
            
        } catch (Exception e) {
            logger.error("Error during data load: {}", e.getMessage(), e);
            throw new RuntimeException("Data load failed", e);
        }
    }

    private static void executeCleanup(AppConfig config, DatabaseConfig dbConfig) {
        try {
            logger.info("-----------------------------------------------------------------");
            logger.info("PHASE 2: CLEANUP");
            logger.info("-----------------------------------------------------------------");
            
            DataCleanup cleanup = new DataCleanup(config, dbConfig);
            cleanup.cleanupAllData();
            
            logger.info("Cleanup completed successfully");
            
        } catch (Exception e) {
            logger.error("Error during cleanup: {}", e.getMessage(), e);
            throw new RuntimeException("Cleanup failed", e);
        }
    }

    private static boolean getBooleanArg(String[] args, String flag, boolean defaultValue) {
        for (String arg : args) {
            if (arg.equalsIgnoreCase(flag)) {
                return true;
            }
            if (arg.equalsIgnoreCase("--no-" + flag.substring(2))) {
                return false;
            }
        }
        return defaultValue;
    }
}
