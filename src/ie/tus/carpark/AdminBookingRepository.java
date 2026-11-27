package ie.tus.carpark;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class AdminBookingRepository {
    public record ManagedBooking(String username, String email, String bayId, LocalDateTime start) {}

    private final BookingRepository bookings;

    public AdminBookingRepository(Clock clock) {
        bookings = new BookingRepository(clock);
    }

    public boolean isAdmin(String username) throws SQLException {
        try (var connection = Database.getConnection()) {
            return isAdmin(connection, username);
        }
    }

    private static boolean isAdmin(Connection connection, String username) throws SQLException {
        String sql = "SELECT role FROM users WHERE username = ?"
                + (connection.getAutoCommit() ? "" : " FOR UPDATE");
        try (var statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setQueryTimeout(5);
            try (var rows = statement.executeQuery()) {
                return rows.next() && "admin".equalsIgnoreCase(rows.getString("role"));
            }
        }
    }

    static void requireAdmin(Connection connection, String username) throws SQLException {
        if (!isAdmin(connection, username)) {
            throw new SQLException("Administrator access is required.");
        }
    }

    public List<ManagedBooking> search(String administrator, String query) throws SQLException {
        String term = Objects.requireNonNullElse(query, "").trim();
        try (var connection = Database.getConnection()) {
            requireAdmin(connection, administrator);
            try (var statement = connection.prepareStatement("""
                    SELECT b.username, COALESCE(u.email, b.email) AS email,
                           b.bay_id, b.slot_start
                    FROM parking_bookings b
                    JOIN users u ON u.username = b.username
                    WHERE ? = ''
                       OR LOCATE(LOWER(?), LOWER(b.username)) > 0
                       OR LOCATE(LOWER(?), LOWER(COALESCE(u.email, b.email, ''))) > 0
                    ORDER BY b.slot_start DESC, b.username, b.bay_id
                    """)) {
                statement.setString(1, term);
                statement.setString(2, term);
                statement.setString(3, term);
                statement.setQueryTimeout(5);
                List<ManagedBooking> result = new ArrayList<>();
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        result.add(new ManagedBooking(rows.getString("username"),
                                rows.getString("email"), rows.getString("bay_id"),
                                rows.getTimestamp("slot_start").toLocalDateTime()));
                    }
                }
                return List.copyOf(result);
            }
        }
    }

    public List<LocalDateTime> availableSlots(String administrator, String targetUser,
                                            String bayId, LocalDate date) throws SQLException {
        try (var connection = Database.getConnection()) {
            requireAdmin(connection, administrator);
        }
        return bookings.availableSlots(targetUser, bayId, date);
    }

    public BookingRepository.Booking assign(String administrator, String targetUser,
                                           String bayId, LocalDateTime slot) throws SQLException {
        return bookings.bookAsAdmin(administrator, targetUser, bayId, slot);
    }

    public BookingRepository.Booking cancel(String administrator, String owner,
                                           String bayId, LocalDateTime slot) throws SQLException {
        return bookings.cancelAsAdmin(administrator, owner, bayId, slot);
    }
}
