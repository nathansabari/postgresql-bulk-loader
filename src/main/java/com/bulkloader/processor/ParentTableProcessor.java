package com.bulkloader.processor;

import com.bulkloader.config.AppConfig;
import com.bulkloader.config.DatabaseConfig;
import com.bulkloader.model.ParentRecord;
import com.bulkloader.util.PerformanceMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

public class ParentTableProcessor {
    private static final Logger logger = LoggerFactory.getLogger(ParentTableProcessor.class);
    
    private final AppConfig config;
    private final DatabaseConfig dbConfig;
    private final PerformanceMetrics metrics;

    public ParentTableProcessor(AppConfig config, DatabaseConfig dbConfig, PerformanceMetrics metrics) {
        this.config = config;
        this.dbConfig = dbConfig;
        this.metrics = metrics;
    }

    public Map<Long, Long> loadAndInsertParentRecords() throws SQLException, InterruptedException, ExecutionException {
        logger.info("Starting parent table processing...");
        
        long totalRecords = getTotalRecordCount();
        logger.info("Total parent records to process: {}", totalRecords);
        
        ConcurrentHashMap<Long, Long> sourceToTargetIdMap = new ConcurrentHashMap<>();
        
        int chunkSize = config.getChunkSize();
        long numChunks = (totalRecords + chunkSize - 1) / chunkSize;
        
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Void>> futures = new ArrayList<>();
            
            for (long i = 0; i < numChunks; i++) {
                long offset = i * chunkSize;
                long limit = Math.min(chunkSize, totalRecords - offset);
                
                Future<Void> future = executor.submit(() -> {
                    processChunk(offset, limit, totalRecords, sourceToTargetIdMap);
                    return null;
                });
                futures.add(future);
            }
            
            for (Future<Void> future : futures) {
                future.get();
            }
        }
        
        logger.info("Parent table processing completed. Total records inserted: {}", sourceToTargetIdMap.size());
        return sourceToTargetIdMap;
    }

    private void processChunk(long offset, long limit, long totalRecords, ConcurrentHashMap<Long, Long> sourceToTargetIdMap) {
        Connection conn = null;
        try {
            conn = dbConfig.getConnection();
            List<ParentRecord> records = fetchRecordsFromStaging(conn, offset, limit);
            
            if (!records.isEmpty()) {
                List<ParentRecord> insertedRecords = insertParentRecordsBatch(conn, records);
                conn.commit();
                
                for (ParentRecord record : insertedRecords) {
                    sourceToTargetIdMap.put(record.getSourceId(), record.getId());
                }
                
                metrics.incrementRecordsProcessed(insertedRecords.size());
                metrics.incrementParentRecords(insertedRecords.size());
                metrics.incrementBatchesProcessed();
                
                if (metrics.getTotalRecordsProcessed() % config.getLogProgressEvery() == 0) {
                    metrics.logProgress(totalRecords);
                }
            }
        } catch (SQLException e) {
            logger.error("Error processing chunk at offset {}: {}", offset, e.getMessage(), e);
            metrics.incrementErrorCount();
            if (conn != null) {
                try {
                    conn.rollback();
                    logger.info("Transaction rolled back for chunk at offset {}", offset);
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
    }

    private List<ParentRecord> fetchRecordsFromStaging(Connection conn, long offset, long limit) throws SQLException {
        List<ParentRecord> records = new ArrayList<>();
        
        String sql = String.format(
            "SELECT id, column1, column2, column3, column4 FROM %s.%s ORDER BY id LIMIT ? OFFSET ?",
            config.getSourceSchema(),
            config.getParentTable()
        );
        
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setLong(1, limit);
            pstmt.setLong(2, offset);
            
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    ParentRecord record = new ParentRecord();
                    record.setSourceId(rs.getLong("id"));
                    record.setColumn1(rs.getString("column1"));
                    record.setColumn2(rs.getString("column2"));
                    record.setColumn3(rs.getString("column3"));
                    record.setColumn4(rs.getInt("column4"));
                    records.add(record);
                }
            }
        }
        
        return records;
    }

    private List<ParentRecord> insertParentRecordsBatch(Connection conn, List<ParentRecord> records) throws SQLException {
        List<ParentRecord> insertedRecords = new ArrayList<>();
        
        String insertSql = String.format(
            "INSERT INTO %s.%s (column1, column2, column3, column4) VALUES (?, ?, ?, ?) RETURNING id",
            config.getTargetSchema(),
            config.getParentTable()
        );
        
        int batchSize = config.getBatchSize();
        
        try (PreparedStatement pstmt = conn.prepareStatement(insertSql)) {
            int count = 0;
            
            for (ParentRecord record : records) {
                pstmt.setString(1, record.getColumn1());
                pstmt.setString(2, record.getColumn2());
                pstmt.setString(3, record.getColumn3());
                pstmt.setInt(4, record.getColumn4());
                pstmt.addBatch();
                
                count++;
                
                if (count % batchSize == 0) {
                    executeBatchAndGetIds(pstmt, records, insertedRecords, count - batchSize, count);
                }
            }
            
            if (count % batchSize != 0) {
                executeBatchAndGetIds(pstmt, records, insertedRecords, (count / batchSize) * batchSize, count);
            }
        }
        
        return insertedRecords;
    }

    private void executeBatchAndGetIds(PreparedStatement pstmt, List<ParentRecord> sourceRecords, 
                                      List<ParentRecord> insertedRecords, int startIdx, int endIdx) throws SQLException {
        try {
            int[] updateCounts = pstmt.executeBatch();
            
            try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                int idx = startIdx;
                while (generatedKeys.next() && idx < endIdx) {
                    ParentRecord record = sourceRecords.get(idx);
                    record.setId(generatedKeys.getLong(1));
                    insertedRecords.add(record);
                    idx++;
                }
            }
        } catch (SQLException e) {
            logger.error("Batch execution failed: {}", e.getMessage());
            throw e;
        }
    }

    private long getTotalRecordCount() throws SQLException {
        String countSql = String.format(
            "SELECT COUNT(*) FROM %s.%s",
            config.getSourceSchema(),
            config.getParentTable()
        );
        
        try (Connection conn = dbConfig.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(countSql)) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        }
        
        return 0;
    }
}
