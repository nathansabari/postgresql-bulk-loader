# Architecture Overview

## High-Level Design

This application uses **JDK 21 Virtual Threads** for high-performance bulk data loading from PostgreSQL staging tables to target tables with parent-child relationships.

```
┌─────────────────────────────────────────────────────────────┐
│                    BulkDataLoader (Main)                     │
│                  - Orchestrates pipeline                     │
│                  - Manages configuration                     │
│                  - Tracks performance metrics                │
└─────────────────────────────────────────────────────────────┘
                            │
            ┌───────────────┴───────────────┐
            ▼                               ▼
┌─────────────────────┐         ┌─────────────────────┐
│ ParentTableProcessor│         │  DataCleanup Module │
│ - Chunk staging data│         │  - Delete parent    │
│ - Parallel insert   │         │  - Delete children  │
│ - Return ID mapping │         │  - Cascade support  │
└─────────────────────┘         └─────────────────────┘
            │
            ▼
┌─────────────────────┐
│ ChildTableProcessor │
│ - Use ID mapping    │
│ - Chunk child data  │
│ - Parallel insert   │
└─────────────────────┘
            │
            ▼
┌─────────────────────────────────────────────────────────────┐
│              HikariCP Connection Pool (40 conns)             │
│                   PostgreSQL Database                        │
└─────────────────────────────────────────────────────────────┘
```

## Thread Model

### Virtual Thread Executor Pattern

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
    List<Future<Void>> futures = new ArrayList<>();
    
    for (each chunk) {
        futures.add(executor.submit(() -> processChunk(...)));
    }
    
    for (Future<Void> future : futures) {
        future.get(); // Wait for completion
    }
}
```

**Benefits:**
- Lightweight threads (minimal stack, park efficiently)
- No thread pool tuning needed
- Scales to 10,000+ concurrent operations
- Automatic work stealing

## Data Flow

### Phase 1: Parent Table Processing

```
Staging Table (1M records)
    │
    ├─ Chunk 1 (10K) ──┐
    ├─ Chunk 2 (10K) ──┼─► Virtual Thread Executor (500 workers)
    ├─ Chunk 3 (10K) ──┤        │
    └─ ... Chunk N ────┘        │
                                ▼
                    ┌─────────────────────────┐
                    │  ConcurrentHashMap      │
                    │  source_id → target_id  │
                    │  (1M entries, ~50MB)    │
                    └─────────────────────────┘
```

**Per Chunk Workflow:**
1. Read 10K records from staging (prepared statement with LIMIT/OFFSET)
2. Batch insert into target table (1000 rows/batch)
3. Collect generated IDs (RETURNING clause)
4. Update shared ConcurrentHashMap
5. Commit transaction
6. Update metrics

### Phase 2: Child Table Processing

```
Child Staging Tables (1:1 to 1:5 ratio)
    │
    ├─ Child Table 1 ──┐
    ├─ Child Table 2 ──┼─► Virtual Thread Executor (5 parallel)
    ├─ Child Table 3 ──┤        │
    └─ ... Table N ────┘        │
                                ▼
        ┌─────────────────────────────────────┐
        │  For Each Table:                    │
        │  1. Read chunks (10K at a time)     │
        │  2. Map parent_id using HashMap     │
        │  3. Batch insert (1000 rows/batch)  │
        │  4. Commit every 10 batches         │
        └─────────────────────────────────────┘
```

## Memory Management

### Memory Footprint (1M Parent Records)

| Component | Size | Notes |
|-----------|------|-------|
| ConcurrentHashMap (ID mapping) | ~50MB | Long→Long mapping |
| Active chunks (500 parallel) | ~200MB | 500 chunks × 10K records × 40 bytes |
| Connection pool | ~20MB | 40 connections |
| JVM overhead | ~100MB | GC, metadata |
| **Total** | **~370MB** | Well within 2GB heap |

**Key Design Choices:**
- ✅ Store only ID mappings, not full parent records
- ✅ Process child tables in chunks to prevent memory exhaustion
- ✅ Commit periodically to reduce transaction memory

**Avoided Anti-Patterns:**
- ❌ CopyOnWriteArrayList for aggregation (O(n²) copy overhead)
- ❌ Loading entire child tables into memory at once
- ❌ Storing full parent objects when only IDs needed

## Transaction Management

### Parent Table Transactions

```java
Connection conn = null;
try {
    conn = dbConfig.getConnection();
    
    // Read chunk
    List<ParentRecord> records = fetchRecords(...);
    
    // Insert batch
    List<ParentRecord> inserted = insertBatch(conn, records);
    
    // Commit chunk
    conn.commit();
    
    // Update shared map
    for (ParentRecord r : inserted) {
        idMap.put(r.getSourceId(), r.getId());
    }
    
} catch (SQLException e) {
    if (conn != null) {
        conn.rollback(); // Rollback on same connection
    }
} finally {
    if (conn != null) {
        conn.close(); // Return to pool
    }
}
```

### Child Table Transactions

```java
// Commit every N batches to balance safety vs. performance
if ((chunkIndex + 1) % config.getCommitEveryBatch() == 0) {
    conn.commit();
}

// Final commit at end
conn.commit();
```

## Error Handling Strategy

### Failure Isolation
- Each chunk operates in its own transaction
- Failed chunk does not affect other chunks
- Rollback is explicit on the active connection
- Error metrics tracked per chunk

### Retry Strategy (Not Implemented)
Current implementation does NOT retry failed chunks. For production:
1. Log failed chunk offsets
2. Track failed source_ids
3. Implement retry queue with exponential backoff
4. Alert on repeated failures

## Configuration Strategy

### Three-Tier Configuration

1. **Application Properties** (`application.properties`)
   - Database credentials
   - Schema names
   - Table mappings
   - Performance tuning

2. **HikariCP Properties** (in `DatabaseConfig.java`)
   - Connection pool size
   - Timeout settings
   - PostgreSQL-specific optimizations

3. **Command-Line Arguments**
   - `--cleanup` / `--no-cleanup`
   - `--cleanup-only`
   - Future: `--chunk-size`, `--batch-size` overrides

## Performance Characteristics

### Time Complexity
- **Parent processing**: O(n) with n = total records
- **ID mapping lookup**: O(1) via ConcurrentHashMap
- **Child processing**: O(m) with m = total child records

### Space Complexity
- **ID mapping**: O(n) where n = parent count
- **Active chunks**: O(c × k) where c = concurrency, k = chunk size
- **Connection pool**: O(p) where p = pool size

### Scalability Limits

| Factor | Current Limit | Bottleneck | Solution |
|--------|--------------|------------|----------|
| Parent records | 10M | Memory for ID map | Distributed cache (Redis) |
| Virtual threads | 10,000 | OS limits | Akka Actors on multiple nodes |
| Connection pool | 100 | PostgreSQL max_connections | PgBouncer connection pooling |
| Chunk size | 50K | Memory per chunk | Reduce chunk size |

## Database Interaction Patterns

### Prepared Statement Reuse
```java
// Batch insert with prepared statement
String sql = "INSERT INTO table (col1, col2) VALUES (?, ?)";
try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
    for (Record r : records) {
        pstmt.setString(1, r.getCol1());
        pstmt.setString(2, r.getCol2());
        pstmt.addBatch();
        
        if (++count % batchSize == 0) {
            pstmt.executeBatch(); // Execute every 1000
        }
    }
    pstmt.executeBatch(); // Execute remainder
}
```

### PostgreSQL-Specific Optimizations
```java
// Enable in HikariCP config
dataSourceConfig.addDataSourceProperty("reWriteBatchedInserts", "true");
```

Converts:
```sql
INSERT INTO table VALUES (?, ?);
INSERT INTO table VALUES (?, ?);
...
```

To:
```sql
INSERT INTO table VALUES (?, ?), (?, ?), ...; -- Single statement
```

**Performance Impact:** 2-3x faster for batch inserts

## Migration Path to Akka Actors

### When to Migrate
- Load volumes exceed 3M-4M records
- Need distributed processing across nodes
- Require advanced backpressure management
- Want sophisticated error recovery

### Akka Actor Model (Future Enhancement)

```
┌─────────────────┐
│ Supervisor Actor│
└────────┬────────┘
         │
    ┌────┴────┬───────────┬────────────┐
    ▼         ▼           ▼            ▼
┌────────┐ ┌────────┐ ┌────────┐ ┌────────┐
│ Reader │ │ Reader │ │ Reader │ │ Reader │
└────┬───┘ └────┬───┘ └────┬───┘ └────┬───┘
     │          │          │          │
     └──────────┴──────────┴──────────┘
                │
         ┌──────┴──────┐
         │ Router      │
         └──────┬──────┘
                │
    ┌───────────┼───────────┐
    ▼           ▼           ▼
┌────────┐ ┌────────┐ ┌────────┐
│ Writer │ │ Writer │ │ Writer │
└────────┘ └────────┘ └────────┘
```

**Key Differences:**
- Reactive streams with backpressure
- Message-driven vs. thread-per-task
- Built-in supervision and restart
- Distributed coordination

## Security Considerations

### SQL Injection Prevention
- ✅ All queries use prepared statements
- ✅ Schema/table names validated from config
- ✅ No user input in SQL strings

### Database Credentials
- Stored in `application.properties`
- **Production:** Use environment variables or secrets manager
- Never log passwords

### Connection Security
- Use SSL/TLS in production: `?ssl=true&sslmode=require`
- Validate server certificates
- Use strong authentication (SCRAM-SHA-256)

## Monitoring & Observability

### Built-in Metrics
- Records processed (total, parent, child)
- Throughput (records/second)
- Batch count
- Error count
- Elapsed time

### Future Enhancements
1. **JMX Metrics**: Expose via MBeans
2. **Prometheus Integration**: Metrics endpoint
3. **Distributed Tracing**: OpenTelemetry spans
4. **Structured Logging**: JSON format for log aggregation

## Testing Strategy

### Unit Tests (Not Implemented)
- Configuration loading
- Batch processing logic
- ID mapping correctness

### Integration Tests (Not Implemented)
- End-to-end with test database
- Transaction rollback scenarios
- Connection pool behavior

### Load Tests (Recommended)
```bash
# Generate 1M staging records
psql -f generate-test-data.sql

# Run load test
time java -Xmx2G -jar target/postgresql-bulk-loader-1.0.0.jar

# Validate results
psql -c "SELECT COUNT(*) FROM target_schema.parent_table;"
```

## Deployment Considerations

### Jenkins Pipeline Example
```groovy
pipeline {
    agent any
    
    stages {
        stage('Build') {
            steps {
                sh 'mvn clean package'
            }
        }
        
        stage('Load Test Data') {
            steps {
                sh '''
                    java -Xmx4G -XX:+UseG1GC \
                      -jar target/postgresql-bulk-loader-1.0.0.jar
                '''
            }
        }
    }
    
    post {
        always {
            archiveArtifacts 'bulk-loader.log'
        }
    }
}
```

### JVM Tuning
```bash
# Recommended settings for 1M records
java -Xmx4G -Xms2G \
     -XX:+UseG1GC \
     -XX:MaxGCPauseMillis=200 \
     -XX:+ParallelRefProcEnabled \
     -jar target/postgresql-bulk-loader-1.0.0.jar
```

## Appendix: Key Files

| File | Purpose | Lines of Code |
|------|---------|---------------|
| `BulkDataLoader.java` | Main orchestrator | ~100 |
| `ParentTableProcessor.java` | Parent table loading | ~200 |
| `ChildTableProcessor.java` | Child table loading | ~170 |
| `DataCleanup.java` | Data deletion | ~200 |
| `DatabaseConfig.java` | HikariCP setup | ~60 |
| `AppConfig.java` | Configuration loader | ~100 |
| `PerformanceMetrics.java` | Metrics tracking | ~80 |
| `pom.xml` | Maven build | ~120 |
| **Total** | | **~1,030** |
