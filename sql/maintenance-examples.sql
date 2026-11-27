-- Optional examples: run only the statements you need as an administrator.
-- Replace example identifiers with IDs from src/parking-bays.csv.
USE user_management;

-- Close a bay for all slots, regardless of bookings.
-- INSERT INTO parking_bay_status (bay_id, available) VALUES ('SHARED-001', FALSE)
-- ON DUPLICATE KEY UPDATE available = FALSE;

-- Reopen the bay. Its existing bookings still apply.
-- UPDATE parking_bay_status SET available = TRUE WHERE bay_id = 'SHARED-001';

-- Older accounts need a valid email before they can book.
-- UPDATE users SET email = 'your-address@example.com' WHERE username = 'your_username';
-- UPDATE users SET role = 'student' WHERE username = 'your_username';
-- UPDATE users SET role = 'staff' WHERE username = 'your_username';

-- Check the installed schema.
SHOW CREATE TABLE users;
SHOW CREATE TABLE parking_bay_status;
SHOW CREATE TABLE parking_bookings;

-- Cancel through the app to send the cancellation email; direct SQL does not send mail.
