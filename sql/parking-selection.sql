USE user_management;

-- Run once if users.role does not already exist. Assign roles separately
-- to verified users. NULL accounts cannot select parking bays.
ALTER TABLE users ADD COLUMN role ENUM('student', 'staff') NULL;

CREATE TABLE IF NOT EXISTS parking_bay_status (
    bay_id VARCHAR(32) PRIMARY KEY,
    available BOOLEAN NOT NULL
);

-- Examples to adapt in your database client:
-- UPDATE users SET role = 'student' WHERE username = 'student_username';
-- UPDATE users SET role = 'staff' WHERE username = 'staff_username';
-- INSERT INTO parking_bay_status (bay_id, available) VALUES ('SHARED-001', FALSE);
-- UPDATE parking_bay_status SET available = TRUE WHERE bay_id = 'SHARED-001';
