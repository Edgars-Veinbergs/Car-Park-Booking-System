package ie.tus.carpark;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class BookingRepository {
    public static final ZoneId CAMPUS_ZONE = ZoneId.of("Europe/Dublin");
    public static final int OPENING_HOUR = 8;
    public static final int CLOSING_HOUR = 18;
    public static final int DAILY_SLOTS = CLOSING_HOUR - OPENING_HOUR;
    public static final int MAX_ACTIVE_BOOKINGS = 5;
    private static final Set<String> BAY_IDS = loadBayIds();
    private final Clock clock;

    public BookingRepository() {
        this(Clock.system(CAMPUS_ZONE));
    }

    public BookingRepository(Clock clock) {
        this.clock = Objects.requireNonNull(clock).withZone(CAMPUS_ZONE);
    }

    public record Booking(String bayId, LocalDateTime start, String email) {
        public Booking(String bayId, LocalDateTime start) {
            this(bayId, start, null);
        }
        public LocalDateTime end() {
            return start.plusHours(1);
        }
    }

    public List<Booking> findByUsername(String username) throws SQLException {
        Objects.requireNonNull(username, "username");
        List<Booking> result = new java.util.ArrayList<>();
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT bay_id, slot_start, email FROM parking_bookings
                     WHERE username = ? ORDER BY slot_start DESC, bay_id
                     """)) {
            statement.setString(1, username);
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    result.add(new Booking(rows.getString("bay_id"),
                            rows.getTimestamp("slot_start").toLocalDateTime(), rows.getString("email")));
                }
            }
        }
        return List.copyOf(result);
    }

    public Map<String, Set<LocalDateTime>> bookedSlots(LocalDate date) throws SQLException {
        Map<String, Set<LocalDateTime>> bookings = new HashMap<>();
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT bay_id, slot_start FROM parking_bookings
                     WHERE slot_start >= ? AND slot_start < ?
                     """)) {
            statement.setTimestamp(1, Timestamp.valueOf(date.atTime(OPENING_HOUR, 0)));
            statement.setTimestamp(2, Timestamp.valueOf(date.atTime(CLOSING_HOUR, 0)));
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    bookings.computeIfAbsent(rows.getString("bay_id"), id -> new HashSet<>())
                            .add(rows.getTimestamp("slot_start").toLocalDateTime());
                }
            }
        }
        Map<String, Set<LocalDateTime>> snapshot = new HashMap<>();
        bookings.forEach((id, slots) -> snapshot.put(id, Set.copyOf(slots)));
        return Map.copyOf(snapshot);
    }

    public List<LocalDateTime> availableSlots(
            String username, String bayId, LocalDate date) throws SQLException {
        validateBay(bayId);
        if (ParkingRepository.checkAccess(username, bayId) != ParkingRepository.Access.AVAILABLE) {
            return List.of();
        }
        Set<LocalDateTime> unavailable = new HashSet<>(
                bookedSlots(date).getOrDefault(bayId, Set.of()));
        unavailable.addAll(accountBookings(username, date));
        return freeHours(date, unavailable);
    }

    public List<String> availableBays(
            String username, List<String> bayIds, LocalDate date) throws SQLException {
        List<String> eligible = ParkingRepository.availableBays(username, bayIds);
        Map<String, Set<LocalDateTime>> booked = bookedSlots(date);
        Set<LocalDateTime> accountSlots = accountBookings(username, date);
        List<String> available = new java.util.ArrayList<>();
        for (String bayId : eligible) {
            Set<LocalDateTime> unavailable = new HashSet<>(booked.getOrDefault(bayId, Set.of()));
            unavailable.addAll(accountSlots);
            if (!freeHours(date, unavailable).isEmpty()) available.add(bayId);
        }
        return List.copyOf(available);
    }

    public Map<String, Integer> occupancy(LocalDate date) throws SQLException {
        Map<String, Integer> counts = new HashMap<>();
        bookedSlots(date).forEach((id, slots) -> counts.put(id, slots.size()));
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement(
                     "SELECT bay_id FROM parking_bay_status WHERE available = FALSE")) {
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) counts.put(rows.getString(1), DAILY_SLOTS);
            }
        }
        return Map.copyOf(counts);
    }

    private List<LocalDateTime> freeHours(LocalDate date, Set<LocalDateTime> unavailable) {
        return ParkingSchedule.availableSlots(date.atTime(OPENING_HOUR, 0),
                date.atTime(CLOSING_HOUR, 0), unavailable, LocalDateTime.now(clock));
    }

    private Set<LocalDateTime> accountBookings(String username, LocalDate date) throws SQLException {
        Set<LocalDateTime> slots = new HashSet<>();
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement("""
                     SELECT slot_start FROM parking_bookings
                     WHERE username = ? AND slot_start >= ? AND slot_start < ?
                     """)) {
            statement.setString(1, username);
            statement.setTimestamp(2, Timestamp.valueOf(date.atTime(OPENING_HOUR, 0)));
            statement.setTimestamp(3, Timestamp.valueOf(date.atTime(CLOSING_HOUR, 0)));
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) slots.add(rows.getTimestamp(1).toLocalDateTime());
            }
        }
        return slots;
    }
    public static List<String> mappedBayIds() {
        return BAY_IDS.stream().sorted().toList();
    }

    public Booking book(String username, String bayId, LocalDateTime slot) throws SQLException {
        return bookInternal(username, bayId, slot, null);
    }

    Booking bookAsAdmin(String administrator, String targetUser,
                        String bayId, LocalDateTime slot) throws SQLException {
        return bookInternal(targetUser, bayId, slot, Objects.requireNonNull(administrator));
    }

    private Booking bookInternal(String username, String bayId, LocalDateTime slot,
                                 String administrator) throws SQLException {
        validateBay(bayId);
        Objects.requireNonNull(slot, "slot");
        ParkingSchedule.validateSlot(slot.toLocalDate().atTime(OPENING_HOUR, 0),
                slot.toLocalDate().atTime(CLOSING_HOUR, 0), slot,
                Set.of(), LocalDateTime.now(clock));

        try (var connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (administrator != null) AdminBookingRepository.requireAdmin(connection, administrator);
                // Lock this account while checking eligibility and making its reservation.
                String role;
                String contactEmail;
                try (var statement = connection.prepareStatement(
                        "SELECT role, email FROM users WHERE username = ? FOR UPDATE")) {
                    statement.setString(1, username);
                    statement.setQueryTimeout(5);
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new SQLException("Please log in again.");
                        role = rows.getString("role");
                        try {
                            contactEmail = UserRepository.normalizeRegistrationEmail(
                                    rows.getString("email"));
                        } catch (IllegalArgumentException missingEmail) {
                            throw new SQLException(
                                    "Add a valid email address to your account before booking.",
                                    missingEmail);
                        }
                    }
                }
                if (!ParkingRepository.canUseBay(role, bayId)) {
                    throw new SQLException("Your account cannot book this parking bay.");
                }
                ensureBookingLimit(connection, username);
                ensureBayOpen(connection, bayId);
                // Recheck the clock immediately before inserting. Unique keys arbitrate
                // concurrent reservations, even from separate running app instances.
                ParkingSchedule.validateSlot(slot.toLocalDate().atTime(OPENING_HOUR, 0),
                        slot.toLocalDate().atTime(CLOSING_HOUR, 0), slot,
                        Set.of(), LocalDateTime.now(clock));
                try (var statement = connection.prepareStatement("""
                        INSERT INTO parking_bookings (bay_id, slot_start, username, email)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    statement.setString(1, bayId);
                    statement.setTimestamp(2, Timestamp.valueOf(slot));
                    statement.setString(3, username);
                    statement.setString(4, contactEmail);
                    statement.setQueryTimeout(5);
                    statement.executeUpdate();
                }
                connection.commit();
                return new Booking(bayId, slot, contactEmail);
            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                if (error instanceof SQLException sql && "23000".equals(sql.getSQLState())) {
                    throw new SQLException(
                            "This bay or your account already has a booking for that hour.",
                            sql.getSQLState(), sql.getErrorCode(), sql);
                }
                throw error;
            }
        }
    }

    /**
     * Confirmation recipients always come from the registered account.
     */
    @Deprecated
    public Booking book(String username, String bayId, LocalDateTime slot, String ignoredEmail)
            throws SQLException {
        return book(username, bayId, slot);
    }

    public Booking cancel(String username, String bayId, LocalDateTime slot) throws SQLException {
        return cancelInternal(username, bayId, slot, null);
    }

    Booking cancelAsAdmin(String administrator, String owner,
                          String bayId, LocalDateTime slot) throws SQLException {
        return cancelInternal(owner, bayId, slot, Objects.requireNonNull(administrator));
    }

    private Booking cancelInternal(String username, String bayId, LocalDateTime slot,
                                   String administrator) throws SQLException {
        validateBay(bayId);
        Objects.requireNonNull(slot, "slot");
        try (var connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (administrator != null) AdminBookingRepository.requireAdmin(connection, administrator);
                String email;
                // Use the same lock order as booking so the allowance is updated safely.
                try (var statement = connection.prepareStatement(
                        "SELECT email FROM users WHERE username = ? FOR UPDATE")) {
                    statement.setString(1, username);
                    statement.setQueryTimeout(5);
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new SQLException("Please log in again.");
                        email = rows.getString("email");
                    }
                }
                try (var statement = connection.prepareStatement("""
                        DELETE FROM parking_bookings
                        WHERE username = ? AND bay_id = ? AND slot_start = ?
                        """)) {
                    statement.setString(1, username);
                    statement.setString(2, bayId);
                    statement.setTimestamp(3, Timestamp.valueOf(slot));
                    statement.setQueryTimeout(5);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException(
                                "This booking is no longer available to cancel. Refresh your bookings.");
                    }
                }
                connection.commit();
                return new Booking(bayId, slot, email);
            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        }
    }

    private void ensureBookingLimit(Connection connection, String username) throws SQLException {
        // The caller holds the account row lock, so another booking for this
        // account must wait until this count and insert have committed.
        try (var statement = connection.prepareStatement("""
                SELECT COUNT(*) FROM parking_bookings
                WHERE username = ? AND slot_start > ?
                """)) {
            statement.setString(1, username);
            // Hourly reservations count until their end time, including active ones.
            statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now(clock).minusHours(1)));
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                rows.next();
                if (rows.getInt(1) >= MAX_ACTIVE_BOOKINGS) {
                    throw new SQLException(
                            "You can have a maximum of 5 active or upcoming bookings. "
                            + "Wait for a booking to finish before booking another slot.");
                }
            }
        }
    }

    private static void ensureBayOpen(Connection connection, String bayId) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT available FROM parking_bay_status WHERE bay_id = ?")) {
            statement.setString(1, bayId);
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                if (rows.next() && !rows.getBoolean(1)) {
                    throw new SQLException("This bay is currently unavailable.");
                }
            }
        }
    }

    private static void validateBay(String bayId) {
        if (!BAY_IDS.contains(bayId)) {
            throw new IllegalArgumentException("Choose a mapped parking bay.");
        }
    }

    private static Set<String> loadBayIds() {
        var stream = BookingRepository.class.getResourceAsStream("/parking-bays.csv");
        if (stream == null) throw new IllegalStateException("Missing parking-bays.csv");
        Set<String> ids = new HashSet<>();
        try (var reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String row;
            while ((row = reader.readLine()) != null) ids.add(row.split(",", 2)[0]);
        } catch (java.io.IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
        return Set.copyOf(ids);
    }
}
