# TUS Athlone Car Park Booking System

A Java Swing application for reserving parking at TUS Athlone. The aim is to make parking easier to plan: students and staff can book a bay before arriving and cancel it when their plans change.

## Features

- Register with a username, password, email address, and student or staff role.
- Pan and zoom around the campus map, select individual bays, or find bays near a building.
- Book one-hour slots between **08:00 and 18:00**, using **Europe/Dublin** time. The default booking date moves to the next day after closing.
- Keep up to **five active or upcoming bookings**. A user cannot book two bays for the same hour, and a bay cannot be booked twice for that hour.
- View and cancel reservations in **My bookings**.
- Receive booking and cancellation emails at the registered account address.
- As an admin, view all bookings, search by username or email, assign bookings, and cancel them. Admin cancellations notify the booking owner.

| Role | Bays allowed |
| --- | --- |
| Student | Student and shared |
| Staff | Staff and shared |
| Admin | All categories |

Admin assignments still follow the receiving user's parking permissions and booking limit. Public registration offers student and staff roles only.

Bay colours show bookings across the selected day: **green** means none booked, **yellow** means some booked, **orange** means at least 80% booked, and **red** means all slots booked or the bay is closed. These are reservation statuses, not live vehicle detection.

## Setup

### Requirements

- JDK 23, matching the project compiler settings.
- Eclipse with Java support and JUnit 4.
- A local MySQL server.
- A Gmail sender account with an app password for email delivery.

The MySQL driver and Jakarta Mail/Angus dependencies are in `lib`. Keep these JARs in the project when importing it.

### 1. Import into Eclipse

Choose **File → Import → General → Existing Projects into Workspace** and select this folder. If the JRE System Library is unbound, select your installed JDK in **Project Properties → Java Build Path → Libraries**.

### 2. Set up the database

Open the SQL files in MySQL Workbench (or another MySQL client) and run them as a database administrator, in this order:

1. [sql/setup.sql](sql/setup.sql) — creates `user_management` and all three tables, including roles, email fields, and booking conflict constraints. It also adds the missing columns from earlier project versions without deleting records.
2. [sql/app-user.sql](sql/app-user.sql) — creates `java_app` and grants the application and test permissions. Replace the password placeholder first. If the account already exists, its password stays unchanged.

For admin access, register an account in the app, then edit and run [sql/admin-account.sql](sql/admin-account.sql). Sign in again afterwards.

The older `parking-selection.sql`, `hourly-bookings.sql`, `account-email.sql`, and `booking-email.sql` files are individual upgrades for existing installations. **They are already covered by `setup.sql`.** [sql/maintenance-examples.sql](sql/maintenance-examples.sql) contains optional bay closures, account updates, and schema checks.

The app connects to `jdbc:mysql://localhost:3306/user_management` as `java_app`. Existing accounts without a role or valid email need those fields filled in before booking. The maintenance examples show how.

### 3. Configure and run

In **Run → Run Configurations → Java Application**, select `ie.tus.carpark.CarParkUI`. Add these variables in the **Environment** tab:

| Variable | Value |
| --- | --- |
| `MYSQL_APP_PASSWORD` | The MySQL password for `java_app` |
| `GMAIL_SMTP_USERNAME` | The Gmail address sending confirmations |
| `GMAIL_SMTP_APP_PASSWORD` | That account's Gmail app password |

Keep credentials out of Git and shared launch configurations. Run `CarParkUI`, register or sign in, then choose a bay and an available slot in the booking popup.

Email uses `smtp.gmail.com:587` with STARTTLS. If sending fails, the booking or cancellation remains saved and the app reports the email problem.

## Project layout

| Location | Contents |
| --- | --- |
| `src/ie/tus/carpark/CarParkUI.java` | Main window, map controls, and tabs |
| `src/ie/tus/carpark/Account.java` | Login and registration |
| `src/ie/tus/carpark/ParkingMapPanel.java` | Map drawing, zooming, and bay selection |
| `src/ie/tus/carpark/BookingDialog.java` | Booking popup |
| `src/ie/tus/carpark/AdminBookingsPanel.java` | Admin booking management |
| `src/ie/tus/carpark/*Repository.java` | Database access and booking rules |
| `src/ie/tus/carpark/BookingConfirmationEmail.java` | Booking and cancellation emails |
| `src/Map.png`, `src/parking-bays.csv` | Campus map and bay coordinates |
| `src/test` | JUnit 4 tests |
| `sql` | Database setup and upgrades |
| `lib` | JDBC and email libraries |

## Tests

Right-click `src/test` or an individual test class in Eclipse and choose **Run As → JUnit Test**. Add `MYSQL_APP_PASSWORD` to the JUnit run configuration for database tests; some tests skip when it is absent. UI tests need a graphical desktop. Database tests create and remove temporary records, so run them against a local development database.

## Notes

The configured hours are 08:00–18:00 each day; the app does not currently account for holidays or campus-specific closures. Student and staff roles are self-selected during registration.

The map uses the TUS Estates parking plan, with some bay boundaries inferred from markings and kerbs. Bay IDs belong to this application. Check campus signs for current parking rules; this project does not guarantee physical access to a space.
