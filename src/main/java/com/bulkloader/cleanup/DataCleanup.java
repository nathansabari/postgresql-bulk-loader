package com.bulkloader.cleanup;

import com.bulkloader.config.AppConfig;
import com.bulkloader.config.DatabaseConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class DataCleanup {
    private static final Logger logger = LoggerFactory.getLogger(DataCleanup.class);
    
    private final AppConfig config;
    private final DatabaseConfig dbConfig;

    public DataCleanup(AppConfig config, DatabaseConfig dbConfig) {
        this.config = config;
        this.dbConfig = dbConfig;
    }

    public void cleanupAllData() {
        logger.info("Starting data cleanup process...");
        long startTime = System.currentTimeMillis();
        
        try (Connection conn = dbConfig.getConnection()) {
            conn.setAutoCommit(false);
            
            long totalDeleted = 0;
            
            totalDeleted += deleteChildTableData(conn);
            
            totalDeleted += deleteParentTableData(conn);
            
            totalDeleted += deleteAdditionalTableData(conn);
            
            conn.commit();
            
            long elapsed = System.currentTimeMillis() - startTime;
            logger.info("Data cleanup completed. Total records deleted: {} in {:.2f} seconds", 
                       totalDeleted, elapsed / 1000.0);
            
        } catch (SQLException e) {
            logger.error("Error during data cleanup: {}", e.getMessage(), e);
            try (Connection conn = dbConfig.getConnection()) {
                conn.rollback();
                logger.error("Cleanup transaction rolled back");
            } catch (SQLException rollbackEx) {
                logger.error("Error during rollback: {}", rollbackEx.getMessage());
            }
        }
    }

    private long deleteChildTableData(Connection conn) throws SQLException {
        logger.info("Deleting child table data...");
        long totalDeleted = 0;
        
        String[] childTables = getChildTableNames();
        
        for (String childTable : childTables) {
            if (childTable != null && !childTable.isEmpty()) {
                long deleted = deleteFromTable(conn, childTable);
                totalDeleted += deleted;
                logger.info("Deleted {} records from child table: {}", deleted, childTable);
            }
        }
        
        return totalDeleted;
    }

    private long deleteParentTableData(Connection conn) throws SQLException {
        logger.info("Deleting parent table data...");
        String parentTable = config.getParentTable();
        long deleted = deleteFromTable(conn, parentTable);
        logger.info("Deleted {} records from parent table: {}", deleted, parentTable);
        return deleted;
    }

    private long deleteAdditionalTableData(Connection conn) throws SQLException {
        logger.info("Deleting additional table data (if any)...");
        long totalDeleted = 0;
        
        List<String> additionalTables = getAdditionalTableNames();
        
        for (String table : additionalTables) {
            try {
                long deleted = deleteFromTable(conn, table);
                totalDeleted += deleted;
                logger.info("Deleted {} records from additional table: {}", deleted, table);
            } catch (SQLException e) {
                logger.warn("Could not delete from table {} (may not exist): {}", table, e.getMessage());
            }
        }
        
        return totalDeleted;
    }

    private long deleteFromTable(Connection conn, String tableName) throws SQLException {
        String deleteSql = String.format(
            "DELETE FROM %s.%s",
            config.getTargetSchema(),
            tableName
        );
        
        try (Statement stmt = conn.createStatement()) {
            int rowsDeleted = stmt.executeUpdate(deleteSql);
            return rowsDeleted;
        }
    }

    private long deleteWithCondition(Connection conn, String tableName, String whereClause) throws SQLException {
        String deleteSql = String.format(
            "DELETE FROM %s.%s WHERE %s",
            config.getTargetSchema(),
            tableName,
            whereClause
        );
        
        try (Statement stmt = conn.createStatement()) {
            int rowsDeleted = stmt.executeUpdate(deleteSql);
            return rowsDeleted;
        }
    }

    private long deleteByDateRange(Connection conn, String tableName, String dateColumn, 
                                   String startDate, String endDate) throws SQLException {
        String deleteSql = String.format(
            "DELETE FROM %s.%s WHERE %s BETWEEN ? AND ?",
            config.getTargetSchema(),
            tableName,
            dateColumn
        );
        
        try (PreparedStatement pstmt = conn.prepareStatement(deleteSql)) {
            pstmt.setString(1, startDate);
            pstmt.setString(2, endDate);
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted;
        }
    }

    private long deleteByIds(Connection conn, String tableName, List<Long> ids) throws SQLException {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            placeholders.append("?");
            if (i < ids.size() - 1) {
                placeholders.append(",");
            }
        }
        
        String deleteSql = String.format(
            "DELETE FROM %s.%s WHERE id IN (%s)",
            config.getTargetSchema(),
            tableName,
            placeholders.toString()
        );
        
        try (PreparedStatement pstmt = conn.prepareStatement(deleteSql)) {
            for (int i = 0; i < ids.size(); i++) {
                pstmt.setLong(i + 1, ids.get(i));
            }
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted;
        }
    }

    private long cascadeDeleteParentAndChildren(Connection conn, List<Long> parentIds) throws SQLException {
        if (parentIds == null || parentIds.isEmpty()) {
            return 0;
        }
        
        long totalDeleted = 0;
        
        String[] childTables = getChildTableNames();
        for (String childTable : childTables) {
            if (childTable != null && !childTable.isEmpty()) {
                totalDeleted += deleteChildrenByParentIds(conn, childTable, parentIds);
            }
        }
        
        totalDeleted += deleteByIds(conn, config.getParentTable(), parentIds);
        
        return totalDeleted;
    }

    private long deleteChildrenByParentIds(Connection conn, String childTable, List<Long> parentIds) throws SQLException {
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < parentIds.size(); i++) {
            placeholders.append("?");
            if (i < parentIds.size() - 1) {
                placeholders.append(",");
            }
        }
        
        String deleteSql = String.format(
            "DELETE FROM %s.%s WHERE parent_id IN (%s)",
            config.getTargetSchema(),
            childTable,
            placeholders.toString()
        );
        
        try (PreparedStatement pstmt = conn.prepareStatement(deleteSql)) {
            for (int i = 0; i < parentIds.size(); i++) {
                pstmt.setLong(i + 1, parentIds.get(i));
            }
            int rowsDeleted = pstmt.executeUpdate();
            return rowsDeleted;
        }
    }

    private long truncateTable(Connection conn, String tableName) throws SQLException {
        String truncateSql = String.format(
            "TRUNCATE TABLE %s.%s CASCADE",
            config.getTargetSchema(),
            tableName
        );
        
        try (Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(truncateSql);
            logger.info("Truncated table: {}", tableName);
            return 0;
        }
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

    private List<String> getAdditionalTableNames() {
        List<String> additionalTables = new ArrayList<>();
        
        return additionalTables;
    }
}
