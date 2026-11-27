-- Existing installations only; existing bookings keep NULL email.
USE user_management;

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
