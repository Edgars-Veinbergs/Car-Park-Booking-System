-- Run as a MySQL administrator AFTER setup.sql.
-- For a NEW java_app account, replace the password before running.
-- An existing account keeps its password. Set MYSQL_APP_PASSWORD to match.
CREATE USER IF NOT EXISTS 'java_app'@'localhost'
    IDENTIFIED BY 'REPLACE_WITH_YOUR_LOCAL_PASSWORD';

-- Runtime permissions. UPDATE on users is needed by SELECT ... FOR UPDATE
-- on MySQL versions that require it, and is used by integration fixtures.
GRANT SELECT, INSERT, UPDATE ON user_management.users TO 'java_app'@'localhost';
GRANT SELECT ON user_management.parking_bay_status TO 'java_app'@'localhost';
GRANT SELECT, INSERT, DELETE ON user_management.parking_bookings TO 'java_app'@'localhost';

-- Integration tests delete their temporary accounts.
GRANT DELETE ON user_management.users TO 'java_app'@'localhost';

-- To deliberately change an EXISTING account password, edit and run separately:
-- ALTER USER 'java_app'@'localhost' IDENTIFIED BY 'YOUR_NEW_LOCAL_PASSWORD';
SHOW GRANTS FOR 'java_app'@'localhost';
