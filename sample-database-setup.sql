-- Sample Database Schema Setup
-- Customize table and column names for your specific use case

-- Create schemas
CREATE SCHEMA IF NOT EXISTS staging_schema;
CREATE SCHEMA IF NOT EXISTS target_schema;

-- ========================================
-- STAGING SCHEMA (Source Data)
-- ========================================

-- Parent staging table
CREATE TABLE IF NOT EXISTS staging_schema.parent_table (
    id BIGSERIAL PRIMARY KEY,
    column1 VARCHAR(255),
    column2 VARCHAR(255),
    column3 TEXT,
    column4 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Child staging tables
CREATE TABLE IF NOT EXISTS staging_schema.child_table_1 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS staging_schema.child_table_2 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS staging_schema.child_table_3 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS staging_schema.child_table_4 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS staging_schema.child_table_5 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- ========================================
-- TARGET SCHEMA (Destination Data)
-- ========================================

-- Parent target table
CREATE TABLE IF NOT EXISTS target_schema.parent_table (
    id BIGSERIAL PRIMARY KEY,
    column1 VARCHAR(255),
    column2 VARCHAR(255),
    column3 TEXT,
    column4 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Child target tables with foreign key constraints
CREATE TABLE IF NOT EXISTS target_schema.child_table_1 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT REFERENCES target_schema.parent_table(id) ON DELETE CASCADE,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS target_schema.child_table_2 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT REFERENCES target_schema.parent_table(id) ON DELETE CASCADE,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS target_schema.child_table_3 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT REFERENCES target_schema.parent_table(id) ON DELETE CASCADE,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS target_schema.child_table_4 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT REFERENCES target_schema.parent_table(id) ON DELETE CASCADE,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS target_schema.child_table_5 (
    id BIGSERIAL PRIMARY KEY,
    parent_id BIGINT REFERENCES target_schema.parent_table(id) ON DELETE CASCADE,
    child_column1 VARCHAR(255),
    child_column2 VARCHAR(255),
    child_column3 INTEGER,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- ========================================
-- INDEXES FOR PERFORMANCE
-- ========================================

-- Parent table indexes
CREATE INDEX IF NOT EXISTS idx_parent_column1 ON target_schema.parent_table(column1);
CREATE INDEX IF NOT EXISTS idx_parent_column4 ON target_schema.parent_table(column4);

-- Child table indexes (foreign keys)
CREATE INDEX IF NOT EXISTS idx_child1_parent_id ON target_schema.child_table_1(parent_id);
CREATE INDEX IF NOT EXISTS idx_child2_parent_id ON target_schema.child_table_2(parent_id);
CREATE INDEX IF NOT EXISTS idx_child3_parent_id ON target_schema.child_table_3(parent_id);
CREATE INDEX IF NOT EXISTS idx_child4_parent_id ON target_schema.child_table_4(parent_id);
CREATE INDEX IF NOT EXISTS idx_child5_parent_id ON target_schema.child_table_5(parent_id);

-- ========================================
-- SAMPLE DATA GENERATION (Optional)
-- ========================================

-- Generate sample staging data (adjust record count as needed)
-- This is an example - customize based on your data requirements

-- Insert sample parent records
INSERT INTO staging_schema.parent_table (column1, column2, column3, column4)
SELECT 
    'Sample-' || i,
    'Data-' || i,
    'Description for record ' || i,
    (i % 1000)
FROM generate_series(1, 1000) AS i;

-- Insert sample child records (1:1 relationship example)
INSERT INTO staging_schema.child_table_1 (parent_id, child_column1, child_column2, child_column3)
SELECT 
    id,
    'Child1-' || id,
    'Value-' || id,
    (id % 100)
FROM staging_schema.parent_table;

-- Insert sample child records (1:4 relationship example)
INSERT INTO staging_schema.child_table_2 (parent_id, child_column1, child_column2, child_column3)
SELECT 
    p.id,
    'Child2-' || p.id || '-' || n,
    'Value-' || p.id || '-' || n,
    ((p.id + n) % 100)
FROM staging_schema.parent_table p
CROSS JOIN generate_series(1, 4) AS n;

-- Analyze tables for query optimization
ANALYZE staging_schema.parent_table;
ANALYZE staging_schema.child_table_1;
ANALYZE staging_schema.child_table_2;
ANALYZE staging_schema.child_table_3;
ANALYZE staging_schema.child_table_4;
ANALYZE staging_schema.child_table_5;

-- ========================================
-- PERFORMANCE OPTIMIZATION TIPS
-- ========================================

-- Before bulk load (optional):
-- ALTER TABLE target_schema.child_table_1 DROP CONSTRAINT IF EXISTS child_table_1_parent_id_fkey;
-- DROP INDEX IF EXISTS idx_parent_column1;

-- After bulk load:
-- ALTER TABLE target_schema.child_table_1 ADD CONSTRAINT child_table_1_parent_id_fkey 
--   FOREIGN KEY (parent_id) REFERENCES target_schema.parent_table(id) ON DELETE CASCADE;
-- CREATE INDEX idx_parent_column1 ON target_schema.parent_table(column1);
-- ANALYZE target_schema.parent_table;
