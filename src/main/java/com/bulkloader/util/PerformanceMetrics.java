package com.bulkloader.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.atomic.AtomicLong;

public class PerformanceMetrics {
    private static final Logger logger = LoggerFactory.getLogger(PerformanceMetrics.class);
    
    private final AtomicLong totalRecordsProcessed = new AtomicLong(0);
    private final AtomicLong totalParentRecords = new AtomicLong(0);
    private final AtomicLong totalChildRecords = new AtomicLong(0);
    private final AtomicLong batchesProcessed = new AtomicLong(0);
    private final AtomicLong errorCount = new AtomicLong(0);
    private long startTime;
    private long endTime;

    public void start() {
        this.startTime = System.currentTimeMillis();
        logger.info("Performance tracking started");
    }

    public void end() {
        this.endTime = System.currentTimeMillis();
    }

    public void incrementRecordsProcessed(long count) {
        totalRecordsProcessed.addAndGet(count);
    }

    public void incrementParentRecords(long count) {
        totalParentRecords.addAndGet(count);
    }

    public void incrementChildRecords(long count) {
        totalChildRecords.addAndGet(count);
    }

    public void incrementBatchesProcessed() {
        batchesProcessed.incrementAndGet();
    }

    public void incrementErrorCount() {
        errorCount.incrementAndGet();
    }

    public long getTotalRecordsProcessed() {
        return totalRecordsProcessed.get();
    }

    public long getTotalParentRecords() {
        return totalParentRecords.get();
    }

    public long getTotalChildRecords() {
        return totalChildRecords.get();
    }

    public long getBatchesProcessed() {
        return batchesProcessed.get();
    }

    public long getErrorCount() {
        return errorCount.get();
    }

    public double getElapsedTimeSeconds() {
        long elapsed = (endTime > 0 ? endTime : System.currentTimeMillis()) - startTime;
        return elapsed / 1000.0;
    }

    public double getRecordsPerSecond() {
        double elapsed = getElapsedTimeSeconds();
        return elapsed > 0 ? totalRecordsProcessed.get() / elapsed : 0;
    }

    public void logProgress(long expectedTotal) {
        double elapsed = getElapsedTimeSeconds();
        long processed = totalRecordsProcessed.get();
        double recordsPerSec = getRecordsPerSecond();
        double percentComplete = expectedTotal > 0 ? (processed * 100.0) / expectedTotal : 0;
        
        logger.info("Progress: {}/{} records ({:.2f}%) | {:.2f} sec | {:.0f} rec/sec | Batches: {} | Errors: {}",
                processed, expectedTotal, percentComplete, elapsed, recordsPerSec, 
                batchesProcessed.get(), errorCount.get());
    }

    public void logFinalStats() {
        double elapsed = getElapsedTimeSeconds();
        logger.info("=================================================================");
        logger.info("BULK LOAD COMPLETED");
        logger.info("=================================================================");
        logger.info("Total Records Processed: {}", totalRecordsProcessed.get());
        logger.info("Parent Records: {}", totalParentRecords.get());
        logger.info("Child Records: {}", totalChildRecords.get());
        logger.info("Total Batches: {}", batchesProcessed.get());
        logger.info("Errors: {}", errorCount.get());
        logger.info("Total Time: {:.2f} seconds ({:.2f} minutes)", elapsed, elapsed / 60.0);
        logger.info("Average Throughput: {:.0f} records/second", getRecordsPerSecond());
        logger.info("=================================================================");
    }
}
