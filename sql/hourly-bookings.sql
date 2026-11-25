USE user_management;

-- A unique bay/hour and a unique user/hour prevent conflicting reservations.
CREATE TABLE IF NOT EXISTS parking_bookings (
    bay_id VARCHAR(32) NOT NULL,
    slot_start DATETIME NOT NULL,
    username VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (bay_id, slot_start),
    UNIQUE KEY one_bay_per_user_hour (username, slot_start),
    KEY bookings_by_date (slot_start)
) ENGINE=InnoDB;

-- Run as a database administrator if java_app needs these permissions.
-- GRANT SELECT, INSERT, DELETE ON user_management.parking_bookings TO 'java_app'@'localhost';
