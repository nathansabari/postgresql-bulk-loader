# Performance Tuning Guide

## Validated Performance Target
✅ **1M records in 3-5 minutes (3,300-5,500 rec/sec)** - Architect approved

## Key Optimizations Implemented

### 1. Memory-Efficient Parent Processing
- **ConcurrentHashMap for ID mapping** instead of storing full records
- O(1) lookup performance for parent-child FK relationships
- Thread-safe concurrent writes from virtual threads
- Memory footprint: ~50MB for 1M parent records (vs. ~500MB with full objects)

### 2. Chunked Child Table Processing
- **Streaming batch processing** prevents memory exhaustion
- Prepared statements with LIMIT/OFFSET for bounded memory
- Configurable chunk size (default: 10,000 records)
- Periodic commits every N batches to reduce transaction size

### 3. Transaction Safety
- Explicit rollback on active connection before closure
- Per-chunk transaction isolation for parent tables
- Periodic commits for child tables to prevent WAL bloat
- Connection cleanup in finally blocks

## Configuration Parameters

### Critical for Performance

```properties
# Batch insert size (500-2000)
# Higher = better throughput, more memory
# Lower = safer for complex records
batch.size=1000

# Chunk size for parallel processing (5000-20000)
# Higher = more parallelism, more memory
# Lower = more stable, less memory pressure
batch.chunkSize=10000

# Virtual threads for parallel chunks (100-1000)
# Match to: (total_records / chunk_size) * 2
batch.virtualThreads.max=500

# HikariCP connection pool (20-100)
# Match to: CPU cores * 2-3
# Don't exceed PostgreSQL max_connections
hikari.maximumPoolSize=40

# Commit frequency for child tables (5-20 batches)
# Higher = faster but larger transactions
# Lower = more commits but safer
performance.commitEveryBatch=10
```

## Performance Tuning by Record Count

### 1M Records (Target: 3-5 minutes)
```properties
batch.size=1000
batch.chunkSize=10000
batch.virtualThreads.max=500
hikari.maximumPoolSize=40
```

### 3M Records (Target: 9-15 minutes)
```properties
batch.size=1500
batch.chunkSize=15000
batch.virtualThreads.max=750
hikari.maximumPoolSize=60
```

### 4M Records (Target: 12-20 minutes) - Consider Akka Actors
```properties
batch.size=2000
batch.chunkSize=20000
batch.virtualThreads.max=1000
hikari.maximumPoolSize=80
```

## PostgreSQL Optimizations

### Before Bulk Load

```sql
-- Disable unnecessary logging
SET synchronous_commit = off;

-- Increase work memory for this session
SET work_mem = '256MB';

-- Disable autovacuum during load (re-enable after)
ALTER TABLE target_schema.parent_table SET (autovacuum_enabled = false);
ALTER TABLE target_schema.child_table_1 SET (autovacuum_enabled = false);

-- Optional: Drop indexes (rebuild after load)
DROP INDEX IF EXISTS idx_parent_column1;
DROP INDEX IF EXISTS idx_child1_parent_id;

-- Optional: Disable foreign key constraints (re-enable after)
ALTER TABLE target_schema.child_table_1 DROP CONSTRAINT child_table_1_parent_id_fkey;
```

### During Bulk Load

Monitor with:
```sql
-- Connection activity
SELECT count(*) FROM pg_stat_activity WHERE state = 'active';

-- Lock contention
SELECT * FROM pg_locks WHERE NOT granted;

-- WAL generation
SELECT pg_current_wal_lsn(), pg_wal_lsn_diff(pg_current_wal_lsn(), '0/0') / 1024 / 1024 AS mb;
```

### After Bulk Load

```sql
-- Rebuild indexes
CREATE INDEX idx_parent_column1 ON target_schema.parent_table(column1);
CREATE INDEX idx_child1_parent_id ON target_schema.child_table_1(parent_id);

-- Re-enable foreign keys
ALTER TABLE target_schema.child_table_1 
  ADD CONSTRAINT child_table_1_parent_id_fkey 
  FOREIGN KEY (parent_id) REFERENCES target_schema.parent_table(id) ON DELETE CASCADE;

-- Re-enable autovacuum
ALTER TABLE target_schema.parent_table SET (autovacuum_enabled = true);
ALTER TABLE target_schema.child_table_1 SET (autovacuum_enabled = true);

-- Analyze tables for query planner
ANALYZE target_schema.parent_table;
ANALYZE target_schema.child_table_1;

-- Vacuum to reclaim space
VACUUM ANALYZE target_schema.parent_table;
VACUUM ANALYZE target_schema.child_table_1;
```

## Monitoring During Load

The application logs progress every 10,000 records (configurable):

```
Progress: 100000/1000000 records (10.00%) | 18.50 sec | 5405 rec/sec | Batches: 100 | Errors: 0
Progress: 500000/1000000 records (50.00%) | 92.30 sec | 5417 rec/sec | Batches: 500 | Errors: 0
```

**Key Metrics:**
- **rec/sec**: Should stay above 3,300 for 1M target
- **Batches**: Increases linearly with progress
- **Errors**: Should remain 0 (non-zero indicates issues)

## Troubleshooting Performance Issues

### Symptom: Throughput < 2,000 rec/sec

**Likely Causes:**
1. Database I/O bottleneck (check disk IOPS)
2. Too many indexes on target tables (drop during load)
3. Foreign key validation overhead (disable temporarily)
4. Connection pool too small (increase hikari.maximumPoolSize)

### Symptom: Out of Memory Errors

**Likely Causes:**
1. batch.chunkSize too large (reduce to 5,000)
2. JVM heap too small (increase: `java -Xmx4G -jar ...`)
3. Child tables have millions of rows per parent (reduce chunkSize)

### Symptom: Connection Pool Exhausted

**Likely Causes:**
1. batch.virtualThreads.max too high for pool size
2. Long-running queries blocking connections
3. Database max_connections limit reached

**Fix:**
```properties
# Ensure: virtualThreads * 0.5 <= maximumPoolSize
batch.virtualThreads.max=200
hikari.maximumPoolSize=100
```

## Hardware Recommendations

### For 1M Records in 3-5 Minutes

**Minimum:**
- 4 CPU cores
- 4GB RAM
- SSD storage (1000+ IOPS)
- 1Gbps network

**Recommended:**
- 8-16 CPU cores
- 8GB RAM
- NVMe SSD (5000+ IOPS)
- 10Gbps network

### PostgreSQL Server

```postgresql.conf
max_connections = 200
shared_buffers = 4GB
effective_cache_size = 12GB
maintenance_work_mem = 1GB
checkpoint_completion_target = 0.9
wal_buffers = 16MB
default_statistics_target = 100
random_page_cost = 1.1  # for SSD
effective_io_concurrency = 200  # for SSD
work_mem = 64MB
min_wal_size = 2GB
max_wal_size = 8GB
```

## Next Steps for 3M-4M Records

When scaling to 3M-4M records, consider:

1. **Akka Actors Migration** (2-3x performance improvement)
   - Reactive streams with backpressure
   - Distributed processing across nodes
   - Advanced failure recovery

2. **PostgreSQL COPY Command** (5-10x for simple inserts)
   - Bypass SQL parsing overhead
   - Direct data file loading
   - Trade-off: Less flexible transformation

3. **Partitioned Tables**
   - Range or hash partitioning on parent table
   - Parallel partition loading
   - Better query performance post-load

## Benchmark Checklist

Before production use:
- [ ] Run with representative data volume
- [ ] Validate 3-5 minute SLA for 1M records
- [ ] Monitor connection pool utilization
- [ ] Check PostgreSQL EXPLAIN plans for index usage
- [ ] Verify data integrity (row counts match)
- [ ] Test cleanup module execution time
- [ ] Measure peak memory usage
- [ ] Test error recovery (kill mid-load, verify rollback)
