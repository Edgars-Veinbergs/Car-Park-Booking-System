-- Existing installations only; setup.sql already includes this.
USE user_management;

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
