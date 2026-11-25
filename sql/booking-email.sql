USE user_management;

-- Run once on an existing installation. Existing bookings keep a NULL email.
ALTER TABLE parking_bookings
    ADD COLUMN email VARCHAR(254) NULL;
