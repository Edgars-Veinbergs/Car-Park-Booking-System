# TUS Athlone Car Park Booking System

Finding a space at TUS Athlone can take time, and arriving on campus with a parking permit does not guarantee that a bay will be free. This project aims to give students and staff a way to plan ahead by finding an eligible bay and reserving it for a specific time slot. It also aims to free up bays when plans change and give administrators a way to remove bookings when necessary.

The application is a Java Swing desktop project backed by MySQL. The current version supports accounts, an interactive campus map, and role-aware bay selection. Time-slot booking and cancellation are planned.

## What the application does today

- **Accounts.** Register as a student or staff member and sign in with a username and password. Passwords are stored as salted PBKDF2 hashes.
- **Campus map.** Drag to pan, scroll to zoom, and hover over a mapped bay to highlight it. The map includes student-only, staff-only, and shared bays across the TUS Athlone campus.
- **Building filter.** Choose a campus building to pan and zoom to its 12 closest mapped bays. Distance is measured on the map.
- **Find parking.** Sign in, open **Find parking**, and choose a building. The second dropdown lists available bay IDs your account is eligible to use among those 12 closest bays. Choosing an ID rechecks availability and, if the check passes, zooms to the bay and marks it green.
- **Direct selection.** Click a bay on the map to run the same availability and role checks. Click the selected bay again or click empty map space to clear the selection.
- **Availability.** MySQL stores bay-level availability overrides. A mapped bay without a status row is treated as available. A green bay is a selection in the current session. Availability is a database status rather than live occupancy data.

### Parking permissions

| Account role | Eligible mapped bays |
| --- | --- |
| Student | Student-only and shared |
| Staff | Staff-only and shared |
| Admin | All mapped permit categories, subject to availability |
| No assigned role | None |

The registration form lets users self-select Student or Staff. Institutional verification is outside the current implementation. Admin is assigned in MySQL to an existing account and is unavailable in public registration.

## Planned booking workflow

1. Choose a campus building and a time slot.
2. View bays that are eligible for your role and available for that slot.
3. Reserve a specific bay and see the booking in your account.
4. Cancel your booking if your plans change, releasing the slot for another user.
5. An administrator can remove a booking when needed and release the slot.

Booking creation, time-slot availability, user cancellation, and administrator booking removal are future features. The database will need to prevent two users from reserving the same bay for overlapping slots, including when requests arrive at the same time. The current availability table stores a single status per bay.

## Run locally

### Requirements

- JDK 23, matching the Eclipse compiler settings in this repository.
- Eclipse IDE with Java Development Tools and JUnit 4 support.
- A local MySQL server. The application connects to `jdbc:mysql://localhost:3306/user_management` as `java_app`.
- MySQL Connector/J, included in [lib](lib/).

### 1. Import the project

In Eclipse, choose **File → Import → General → Existing Projects into Workspace**, select the repository root, and finish the import. If the JRE System Library is unbound, open **Project Properties → Java Build Path → Libraries** and select your installed JDK. The repository uses `src` as its source folder and `bin` for compiled output.

### 2. Prepare MySQL

Use a MySQL administrator account for setup. For a fresh local database, create the schema and base account table first. Preserve your existing schema and accounts if you already have them.

```sql
CREATE DATABASE IF NOT EXISTS user_management;
USE user_management;

CREATE TABLE IF NOT EXISTS users (
    username VARCHAR(255) PRIMARY KEY,
    password_hash VARCHAR(255) NOT NULL
);
```

Apply [sql/parking-selection.sql](sql/parking-selection.sql) to add the role column and create `parking_bay_status`. If `users.role` already exists, skip the script's `ALTER TABLE` statement and run the table creation separately. Existing accounts with a null role need a role assigned before they can select a bay.

Create or configure the local MySQL account `java_app`. The running application needs `SELECT` and `INSERT` on `user_management.users` and `SELECT` on `user_management.parking_bay_status`. Running the repository integration tests also requires `DELETE` on the test database's `users` table so the test can clean up its temporary account.

### 3. Configure and start the app

1. In Eclipse, open **Run → Run Configurations…** and select or create a **Java Application** configuration for `ie.tus.carpark.CarParkUI`.
2. In **Environment**, add `MYSQL_APP_PASSWORD` and set it to the MySQL password for `java_app`. Keep the password out of the repository and out of shared launch files.
3. Run the configuration. Register or log in, then choose a bay on the map or use **Find parking**.

### Optional database examples

To mark a mapped bay unavailable and later reopen it:

```sql
USE user_management;

INSERT INTO parking_bay_status (bay_id, available)
VALUES ('SHARED-001', FALSE)
ON DUPLICATE KEY UPDATE available = FALSE;

UPDATE parking_bay_status
SET available = TRUE
WHERE bay_id = 'SHARED-001';
```

To assign admin access, first register the account through the app so it has a valid password hash. Run the column change only if the current enum lacks `admin`. Replace the example username with the actual account.

```sql
USE user_management;

ALTER TABLE users
    MODIFY COLUMN role ENUM('student', 'staff', 'admin') NULL;

UPDATE users
SET role = 'admin'
WHERE username = 'your_admin_username';
```

## Project structure

| File or folder | Responsibility |
| --- | --- |
| [CarParkUI.java](src/ie/tus/carpark/CarParkUI.java) | Main Swing window, building filter, sign-in state, and selection feedback |
| [ParkingMapPanel.java](src/ie/tus/carpark/ParkingMapPanel.java) | Map rendering, animated zoom, bay hit detection, and highlights |
| [ParkingPicker.java](src/ie/tus/carpark/ParkingPicker.java) | Building and available-bay dropdowns |
| [Account.java](src/ie/tus/carpark/Account.java) | Login and registration screens |
| [UserRepository.java](src/ie/tus/carpark/UserRepository.java) | Account queries and registration |
| [ParkingRepository.java](src/ie/tus/carpark/ParkingRepository.java) | Role checks and bay availability queries |
| [PasswordUtil.java](src/ie/tus/carpark/PasswordUtil.java) and [Database.java](src/ie/tus/carpark/Database.java) | Password hashing and verification, and JDBC connection setup |
| [src/Map.png](src/Map.png) and [src/parking-bays.csv](src/parking-bays.csv) | Campus map and bay polygons in original image coordinates |
| [src/test](src/test) | JUnit 4 tests |
| [sql](sql/) | Database setup for role-aware bay selection |

The map is based on the TUS Estates parking plan. Bay IDs are application identifiers. Some boundaries were inferred from adjacent bay lines and kerbs, and coverage is limited to mapped bays. Use posted signs for current campus parking rules. [TUS Athlone campus parking](https://tus.ie/estates/athlone/parking/)

## Tests and development

In Eclipse, right-click a class under the `test` package and select **Run As → JUnit Test**, or run the package to execute the suite. Refresh the project with **F5** if a test file added outside Eclipse does not appear.

- **AccountTest** and **CarParkUITest** exercise the Swing UI. Run them in a graphical desktop session.
- **PasswordUtilTest** checks password verification, salted hashes, and rejection of an invalid hash format.
- **DatabaseTest** checks the missing-password error or runs a live `SELECT 1`, depending on the environment.
- **UserRepositoryTest** checks registration, the stored role, and login against MySQL. It creates and deletes a temporary account. Use a local test database and set `MYSQL_APP_PASSWORD` in the **JUnit** launch configuration. The MySQL-dependent tests skip when the password is absent.
