-- Run as a MySQL administrator. Creates a fresh database or upgrades
-- the original project schema without deleting accounts or bookings.
-- Existing tables must retain the primary/unique keys defined below.
CREATE DATABASE IF NOT EXISTS user_management;
USE user_management;

CREATE TABLE IF NOT EXISTS users (
    username VARCHAR(255) PRIMARY KEY,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('student', 'staff', 'admin') NULL,
    email VARCHAR(254) NULL
) ENGINE=InnoDB;

-- Add users.role only if it is missing.
SET @ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'users'
              AND column_name = 'role'),
    'SELECT 1',
    'ALTER TABLE users ADD COLUMN role ENUM(''student'', ''staff'', ''admin'') NULL');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;

ALTER TABLE users MODIFY COLUMN role ENUM('student', 'staff', 'admin') NULL;

-- Add users.email only if it is missing.
SET @ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'users'
              AND column_name = 'email'),
    'SELECT 1',
    'ALTER TABLE users ADD COLUMN email VARCHAR(254) NULL');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;

CREATE TABLE IF NOT EXISTS parking_bay_status (
    bay_id VARCHAR(32) PRIMARY KEY,
    available BOOLEAN NOT NULL
) ENGINE=InnoDB;

-- Unique keys prevent duplicate bay/hour and user/hour reservations.
CREATE TABLE IF NOT EXISTS parking_bookings (
    bay_id VARCHAR(32) NOT NULL,
    slot_start DATETIME NOT NULL,
    username VARCHAR(255) NOT NULL,
    email VARCHAR(254) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (bay_id, slot_start),
    UNIQUE KEY one_bay_per_user_hour (username, slot_start),
    KEY bookings_by_date (slot_start)
) ENGINE=InnoDB;

-- Add parking_bookings.email only if it is missing.
SET @ddl = IF(
    EXISTS (SELECT 1 FROM information_schema.columns
            WHERE table_schema = DATABASE() AND table_name = 'parking_bookings'
              AND column_name = 'email'),
    'SELECT 1',
    'ALTER TABLE parking_bookings ADD COLUMN email VARCHAR(254) NULL');
PREPARE migration FROM @ddl;
EXECUTE migration;
DEALLOCATE PREPARE migration;
