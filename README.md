# PostgreSQL Bulk Data Loader

High-performance bulk data loader using **JDK 21 Virtual Threads** for loading millions of records into PostgreSQL with parent-child table relationships.

## Features

- **JDK 21 Virtual Threads**: Concurrent processing with 500+ parallel workers
- **HikariCP Connection Pooling**: Optimized for PostgreSQL with 20-50 connections
- **Batched Inserts**: 500-1000 rows per batch for maximum throughput
- **Parent-Child Relationships**: Handles 1:1 to 1:5 child record ratios
- **Performance Metrics**: Real-time progress tracking with records/second metrics
- **Data Cleanup**: Automated deletion of test data after execution
- **Jenkins-Ready**: Comprehensive logging suitable for CI/CD pipelines

## Performance Estimates

✅ **Architect-Validated Performance Targets**

| Records | Expected Time | Throughput |
|---------|--------------|------------|
| 1M      | 3-5 minutes  | 3,300-5,500 rec/sec |
| 3M      | 9-15 minutes | 3,300-5,500 rec/sec |
| 4M      | 12-20 minutes| 3,300-5,500 rec/sec |

**Key Optimizations:**
- ConcurrentHashMap for O(1) parent-child ID mapping
- Chunked processing prevents memory exhaustion
- Thread-safe transaction management with proper rollback
- Prepared statement batching with PostgreSQL reWriteBatchedInserts

## Prerequisites

- JDK 21 or higher
- Maven 3.6+
- PostgreSQL database (source and target schemas)

## Configuration

Edit `src/main/resources/application.properties`:

```properties
# Database Configuration
db.url=jdbc:postgresql://localhost:5432/your_database
db.username=your_username
db.password=your_password
db.schema.source=staging_schema
db.schema.target=target_schema

# Table Configuration (customize for your schema)
table.parent=parent_table
table.child1=child_table_1
table.child2=child_table_2
table.child3=child_table_3
table.child4=child_table_4
table.child5=child_table_5

# Performance Tuning
batch.size=1000
batch.chunkSize=10000
batch.virtualThreads.max=500
hikari.maximumPoolSize=40
```

## Build

```bash
mvn clean package
```

This creates an executable JAR: `target/postgresql-bulk-loader-1.0.0.jar`

## Usage

### Run with data load and cleanup (default):
```bash
java -jar target/postgresql-bulk-loader-1.0.0.jar
```

### Run data load only (skip cleanup):
```bash
java -jar target/postgresql-bulk-loader-1.0.0.jar --no-cleanup
```

### Run cleanup only (skip data load):
```bash
java -jar target/postgresql-bulk-loader-1.0.0.jar --cleanup-only
```

## Jenkins Integration

```groovy
stage('Load Test Data') {
    steps {
        sh 'java -jar target/postgresql-bulk-loader-1.0.0.jar'
    }
}
```

Exit codes:
- `0`: Success
- `1`: Failure

## Project Structure

```
src/main/java/com/bulkloader/
├── BulkDataLoader.java          # Main orchestrator
├── config/
│   ├── AppConfig.java            # Configuration loader
│   └── DatabaseConfig.java       # HikariCP setup
├── model/
│   ├── ParentRecord.java         # Parent entity
│   └── ChildRecord.java          # Child entity
├── processor/
│   ├── ParentTableProcessor.java # Parent table loader (Virtual Threads)
│   └── ChildTableProcessor.java  # Child table loader (Virtual Threads)
├── cleanup/
│   └── DataCleanup.java          # Data deletion module
└── util/
    └── PerformanceMetrics.java   # Metrics tracking
```

## Customization

### Table Schema

Update model classes (`ParentRecord.java`, `ChildRecord.java`) to match your schema:

```java
// Example: Add more columns
private String newColumn;
```

Update processor SQL queries to include new columns.

### Cleanup Logic

Modify `DataCleanup.java` to add custom deletion logic:

```java
// Delete by date range
deleteByDateRange(conn, "my_table", "created_at", "2024-01-01", "2024-12-31");

// Delete by specific IDs
List<Long> ids = Arrays.asList(1L, 2L, 3L);
deleteByIds(conn, "my_table", ids);

// Cascade delete
cascadeDeleteParentAndChildren(conn, parentIds);
```

## Performance Tuning

See [PERFORMANCE_TUNING.md](PERFORMANCE_TUNING.md) for comprehensive optimization guide.

### Quick Tuning for Different Loads:

**1M Records (recommended settings):**
```properties
batch.size=1000
batch.chunkSize=10000
hikari.maximumPoolSize=40
batch.virtualThreads.max=500
```

**3M-4M Records:**
```properties
batch.size=1500
batch.chunkSize=15000
hikari.maximumPoolSize=60
batch.virtualThreads.max=750
```

### Critical PostgreSQL Optimizations:

```sql
-- Before load: Disable constraints and indexes
ALTER TABLE target_schema.child_table_1 DROP CONSTRAINT child_table_1_parent_id_fkey;
DROP INDEX IF EXISTS idx_parent_column1;

-- After load: Rebuild and analyze
CREATE INDEX idx_parent_column1 ON target_schema.parent_table(column1);
ALTER TABLE target_schema.child_table_1 
  ADD CONSTRAINT child_table_1_parent_id_fkey 
  FOREIGN KEY (parent_id) REFERENCES target_schema.parent_table(id) ON DELETE CASCADE;
ANALYZE target_schema.parent_table;
```

## Migration to Akka Actors

For 3M+ records, consider migrating to Akka Actors for 2-3x performance improvement. The current architecture is designed to facilitate this migration.

## Logging

Logs are written to:
- Console (stdout) - for Jenkins
- `bulk-loader.log` file

Adjust log levels in `src/main/resources/logback.xml`.

## License

Internal use only.
