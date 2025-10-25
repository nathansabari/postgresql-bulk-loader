package com.bulkloader.processor;

import com.bulkloader.config.AppConfig;
import com.bulkloader.config.DatabaseConfig;
import com.bulkloader.model.ChildRecord;
import com.bulkloader.model.ParentRecord;
import com.bulkloader.util.PerformanceMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.stream.Collectors;

public class ChildTableProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ChildTableProcessor.class);
    
    private final AppConfig config;
    private final DatabaseConfig dbConfig;
    private final PerformanceMetrics metrics;

    public ChildTableProcessor(AppConfig config, DatabaseConfig dbConfig, PerformanceMetrics metrics) {
        this.config = config;
        this.dbConfig = dbConfig;
        this.metrics = metrics;
    }

    public void loadAndInsertChildRecords(Map<Long, Long> sourceIdToTargetIdMap) throws InterruptedException, ExecutionException {
        logger.info("Starting child table processing for {} parent records...", sourceIdToTargetIdMap.size());
        
        String[] childTables = getChildTableNames();
        
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Long>> futures = new ArrayList<>();
            
            for (String childTable : childTables) {
                if (childTable != null && !childTable.isEmpty()) {
                    Future<Long> future = executor.submit(() -> 
                        processChildTable(childTable, sourceIdToTargetIdMap)
                    );
                    futures.add(future);
                }
            }
            
            long totalChildRecords = 0;
            for (Future<Long> future : futures) {
                totalChildRecords += future.get();
            }
            
            logger.info("Child table processing completed. Total child records inserted: {}", totalChildRecords);
        }
    }

    private long processChildTable(String childTable, Map<Long, Long> sourceIdToTargetIdMap) {
        logger.info("Processing child table: {}", childTable);
        long recordsInserted = 0;
        Connection conn = null;
        
        try {
            conn = dbConfig.getConnection();
            long totalRecords = getChildTableRecordCount(conn, childTable);
            logger.info("Total child records to process for {}: {}", childTable, totalRecords);
            
            int chunkSize = config.getChunkSize();
            long numChunks = (totalRecords + chunkSize - 1) / chunkSize;
            
            for (long i = 0; i < numChunks; i++) {
                long offset = i * chunkSize;
                long limit = Math.min(chunkSize, totalRecords - offset);
                
                List<ChildRecord> childRecords = fetchChildRecordsFromStagingChunked(conn, childTable, offset, limit);
                
                if (!childRecords.isEmpty()) {
                    for (ChildRecord child : childRecords) {
                        Long targetParentId = sourceIdToTargetIdMap.get(child.getParentId());
                        if (targetParentId != null) {
                            child.setParentId(targetParentId);
                        }
                    }
                    
                    long inserted = insertChildRecordsBatch(conn, childTable, childRecords);
                    recordsInserted += inserted;
                    
                    if ((i + 1) % config.getCommitEveryBatch() == 0) {
                        conn.commit();
                        logger.debug("Committed batch {} of {} for {}", i + 1, numChunks, childTable);
                    }
                }
            }
            
            conn.commit();
            
            metrics.incrementChildRecords(recordsInserted);
            metrics.incrementBatchesProcessed();
            
            logger.info("Inserted {} records into child table: {}", recordsInserted, childTable);
        } catch (SQLException e) {
            logger.error("Error processing child table {}: {}", childTable, e.getMessage(), e);
            metrics.incrementErrorCount();
            if (conn != null) {
                try {
                    conn.rollback();
                    logger.info("Transaction rolled back for child table {}", childTable);
                } catch (SQLException rollbackEx) {
                    logger.error("Error during rollback: {}", rollbackEx.getMessage());
                }
            }
        } finally {
            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException e) {
                    logger.error("Error closing connection: {}", e.getMessage());
                }
            }
        }
        
        return recordsInserted;
    }

    private List<ChildRecord> fetchChildRecordsFromStagingChunked(Connection conn, String childTable, long offset, long limit) throws SQLException {
        List<ChildRecord> records = new ArrayList<>();
        
        String sql = String.format(
            "SELECT parent_id, child_column1, child_column2, child_column3 FROM %s.%s ORDER BY id LIMIT ? OFFSET ?",
            config.getSourceSchema(),
            childTable
        );
        
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, limit);
            pstmt.setLong(2, offset);
            
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    ChildRecord record = new ChildRecord();
                    record.setParentId(rs.getLong("parent_id"));
                    record.setChildColumn1(rs.getString("child_column1"));
                    record.setChildColumn2(rs.getString("child_column2"));
                    record.setChildColumn3(rs.getInt("child_column3"));
                    record.setTableName(childTable);
                    records.add(record);
                }
            }
        }
        
        return records;
    }
    
    private long getChildTableRecordCount(Connection conn, String childTable) throws SQLException {
        String countSql = String.format(
            "SELECT COUNT(*) FROM %s.%s",
            config.getSourceSchema(),
            childTable
        );
        
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(countSql)) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        }
        
        return 0;
    }

    private long insertChildRecordsBatch(Connection conn, String childTable, List<ChildRecord> records) throws SQLException {
        String insertSql = String.format(
            "INSERT INTO %s.%s (parent_id, child_column1, child_column2, child_column3) VALUES (?, ?, ?, ?)",
            config.getTargetSchema(),
            childTable
        );
        
        int batchSize = config.getBatchSize();
        long totalInserted = 0;
        
        try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
            int count = 0;
            
            for (ChildRecord record : records) {
                pstmt.setLong(1, record.getParentId());
                pstmt.setString(2, record.getChildColumn1());
                pstmt.setString(3, record.getChildColumn2());
                pstmt.setInt(4, record.getChildColumn3());
                pstmt.addBatch();
                
                count++;
                
                if (count % batchSize == 0) {
                    int[] updateCounts = pstmt.executeBatch();
                    totalInserted += updateCounts.length;
                }
            }
            
            if (count % batchSize != 0) {
                int[] updateCounts = pstmt.executeBatch();
                totalInserted += updateCounts.length;
            }
        }
        
        return totalInserted;
    }

    private String[] getChildTableNames() {
        return new String[] {
            config.getChildTable1(),
            config.getChildTable2(),
            config.getChildTable3(),
            config.getChildTable4(),
            config.getChildTable5()
        };
    }
}
