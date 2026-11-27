-- Existing installations only; setup.sql already includes this.
USE user_management;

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

CREATE TABLE IF NOT EXISTS parking_bay_status (
    bay_id VARCHAR(32) PRIMARY KEY,
    available BOOLEAN NOT NULL
) ENGINE=InnoDB;
