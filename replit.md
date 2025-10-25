# PostgreSQL Bulk Data Loader

## Project Overview
High-performance bulk data loader built with JDK 21 Virtual Threads for loading 1M+ records into PostgreSQL. Designed for recurring load testing with parent-child table relationships.

## Recent Changes
- 2025-10-25: Initial project creation
- Built with plain Java (no Spring framework)
- JDK 21 Virtual Threads for concurrent batch processing
- HikariCP connection pooling
- Comprehensive data cleanup module

## Architecture
- **Language**: Java 21
- **Build Tool**: Maven
- **Database**: PostgreSQL (same DB, different schemas for source/target)
- **Concurrency**: Virtual Threads (Executors.newVirtualThreadPerTaskExecutor)
- **Connection Pool**: HikariCP (40 connections, optimized for PostgreSQL)

## Key Components
1. **ParentTableProcessor**: Processes parent records in parallel chunks
2. **ChildTableProcessor**: Handles child table inserts with FK relationships
3. **DataCleanup**: Deletes test data after execution
4. **PerformanceMetrics**: Tracks throughput and progress

## Performance Target
- 1M records: 3-5 minutes (~3,300-5,500 rec/sec)
- 3M+ records: Future migration to Akka Actors for 2-3x improvement

## Configuration
All settings in `src/main/resources/application.properties`:
- Database connection (URL, username, password, schemas)
- Table names (parent and 5 child tables)
- Batch sizes and thread counts
- Performance tuning parameters

## Usage
```bash
# Build
mvn clean package

# Run (load + cleanup)
java -jar target/postgresql-bulk-loader-1.0.0.jar

# Load only (no cleanup)
java -jar target/postgresql-bulk-loader-1.0.0.jar --no-cleanup

# Cleanup only
java -jar target/postgresql-bulk-loader-1.0.0.jar --cleanup-only
```

## User Preferences
- Prefers plain Java over frameworks
- Jenkins pipeline integration required
- Table/column names should remain as placeholders for user customization
- Future migration path to Akka Actors for higher loads (3M-4M records)
