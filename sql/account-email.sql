USE user_management;

-- Run once for existing installations. Existing accounts retain NULL email.
ALTER TABLE users ADD COLUMN email VARCHAR(254) NULL;
