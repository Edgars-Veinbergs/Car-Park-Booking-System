package test;

import ie.tus.carpark.BookingRepository;
import ie.tus.carpark.Database;
import ie.tus.carpark.PasswordUtil;
import ie.tus.carpark.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class BookingRepositoryTest {
    private final BookingRepository bookings = new BookingRepository(Clock.fixed(
            Instant.parse("2090-01-01T07:00:00Z"), ZoneId.of("Europe/Dublin")));
    private final LocalDate date = LocalDate.of(2091, 1, 1)
            .plusDays(java.util.concurrent.ThreadLocalRandom.current().nextInt(36500));
    private String firstUser;
    private String secondUser;

    @Before
    public void createTestAccounts() throws Exception {
        String password = System.getenv("MYSQL_APP_PASSWORD");
        assumeTrue("MySQL integration test requires MYSQL_APP_PASSWORD",
                password != null && !password.isBlank());
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        firstUser = "slot_a_" + suffix;
        secondUser = "slot_b_" + suffix;
        String hash = PasswordUtil.hashPassword("test-password-123".toCharArray());
        UserRepository.register(firstUser, hash, "student", "student@example.com");
        UserRepository.register(secondUser, hash, "student", "other@example.com");
    }

    @After
    public void removeTestAccountsAndBookings() throws SQLException {
        if (firstUser == null) return;
        try (var connection = Database.getConnection()) {
            for (String table : new String[] {"parking_bookings", "users"}) {
                try (var statement = connection.prepareStatement(
                        "DELETE FROM " + table + " WHERE username IN (?, ?)")) {
                    statement.setString(1, firstUser);
                    statement.setString(2, secondUser);
                    statement.executeUpdate();
                }
            }
        }
    }

    @Test
    public void bookingRemovesOnlyTheChosenHourOnThatDate() throws Exception {
        var slot = date.atTime(8, 0);
        bookings.book(firstUser, "SHARED-001", slot);
        assertFalse(bookings.availableSlots(firstUser, "SHARED-001", date).contains(slot));
        assertEquals(9, bookings.availableSlots(firstUser, "SHARED-001", date).size());
        assertEquals(10, bookings.availableSlots(firstUser, "SHARED-001", date.plusDays(1)).size());
        assertTrue(bookings.bookedSlots(date).get("SHARED-001").contains(slot));
        assertThrows(SQLException.class, () -> bookings.book(secondUser, "SHARED-001", slot));
    }

    @Test
    public void studentCannotBookStaffBayOrTwoBaysInTheSameHour() throws Exception {
        var slot = date.atTime(9, 0);
        assertThrows(SQLException.class, () -> bookings.book(firstUser, "STAFF-001", slot));
        assertThrows(IllegalArgumentException.class, () ->
                bookings.book(firstUser, "UNKNOWN-001", slot));
        bookings.book(firstUser, "SHARED-001", slot);
        assertThrows(SQLException.class, () -> bookings.book(firstUser, "SHARED-002", slot));
        bookings.book(firstUser, "SHARED-002", slot.plusHours(1));
    }

    @Test
    public void simultaneousBookingsHaveExactlyOneWinner() throws Exception {
        var start = new CountDownLatch(1);
        var slot = date.atTime(10, 0);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> attemptBooking(start, firstUser, slot));
            var second = executor.submit(() -> attemptBooking(start, secondUser, slot));
            start.countDown();
            int successes = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
            assertEquals(1, successes);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void fullyBookedDayIsRemovedFromTheBuildingPicker() throws Exception {
        for (int hour = 8; hour < 18; hour++) {
            bookings.book(hour < 13 ? firstUser : secondUser, "SHARED-001", date.atTime(hour, 0));
        }
        assertTrue(bookings.availableSlots(secondUser, "SHARED-001", date).isEmpty());
        assertFalse(bookings.availableBays(secondUser,
                java.util.List.of("SHARED-001", "SHARED-002"), date).contains("SHARED-001"));
        assertEquals(Integer.valueOf(10), bookings.occupancy(date).get("SHARED-001"));
    }

    @Test
    public void myBookingsShowsOnlyTheRequestedAccount() throws Exception {
        var start = date.atTime(8, 0);
        bookings.book(firstUser, "SHARED-001", start);
        bookings.book(secondUser, "SHARED-002", start.plusHours(1));

        var mine = bookings.findByUsername(firstUser);

        assertEquals(1, mine.size());
        assertEquals("SHARED-001", mine.get(0).bayId());
        assertEquals(start, mine.get(0).start());
        assertTrue(bookings.findByUsername("unknown_test_account").isEmpty());
    }

    @Test
    public void bookingUsesTheEmailSavedOnTheAccount() throws Exception {
        bookings.book(firstUser, "SHARED-001", date.atTime(8, 0));
        assertEquals("student@example.com", bookings.findByUsername(firstUser).get(0).email());
    }

    @Test
    public void oldAccountWithoutEmailMustAddOneBeforeBooking() throws Exception {
        try (var connection = Database.getConnection();
             var statement = connection.prepareStatement("DELETE FROM users WHERE username = ?")) {
            statement.setString(1, firstUser);
            statement.executeUpdate();
        }
        UserRepository.register(firstUser,
                PasswordUtil.hashPassword("test-password-123".toCharArray()), "student");
        SQLException error = assertThrows(SQLException.class, () ->
                bookings.book(firstUser, "SHARED-001", date.atTime(8, 0)));
        assertTrue(error.getMessage().toLowerCase().contains("email"));
        assertTrue(bookings.findByUsername(firstUser).isEmpty());
    }
    @Test
    public void sixthUpcomingBookingIsRejectedButAnotherUserCanStillBook() throws Exception {
        for (int day = 0; day < 5; day++) {
            bookings.book(firstUser, "SHARED-001", date.plusDays(day).atTime(8, 0));
        }

        SQLException error = assertThrows(SQLException.class, () ->
                bookings.book(firstUser, "SHARED-001", date.plusDays(5).atTime(8, 0)));

        assertTrue(error.getMessage().contains("maximum of 5"));
        assertEquals(5, bookings.findByUsername(firstUser).size());
        bookings.book(secondUser, "SHARED-002", date.plusDays(5).atTime(8, 0));
        assertEquals(1, bookings.findByUsername(secondUser).size());
    }

    @Test
    public void completedBookingDoesNotCountTowardsTheLimit() throws Exception {
        bookings.book(firstUser, "SHARED-001", date.atTime(8, 0));
        BookingRepository afterFirstBookingEnds = new BookingRepository(Clock.fixed(
                date.atTime(9, 0).atZone(ZoneId.of("Europe/Dublin")).toInstant(),
                ZoneId.of("Europe/Dublin")));

        for (int day = 1; day <= 5; day++) {
            afterFirstBookingEnds.book(firstUser, "SHARED-001",
                    date.plusDays(day).atTime(8, 0));
        }

        assertEquals(6, bookings.findByUsername(firstUser).size());
        assertThrows(SQLException.class, () -> afterFirstBookingEnds.book(
                firstUser, "SHARED-001", date.plusDays(6).atTime(8, 0)));
    }

    @Test
    public void simultaneousRequestsCannotPushAnAccountAboveFiveBookings() throws Exception {
        for (int hour = 8; hour < 12; hour++) {
            bookings.book(firstUser, "SHARED-001", date.atTime(hour, 0));
        }
        CountDownLatch start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() ->
                    attemptLimitedBooking(start, date.atTime(12, 0)));
            var second = executor.submit(() ->
                    attemptLimitedBooking(start, date.atTime(13, 0)));
            start.countDown();
            assertEquals(1, (first.get() ? 1 : 0) + (second.get() ? 1 : 0));
            assertEquals(5, bookings.findByUsername(firstUser).size());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void cancellationReleasesTheBayAndOneBookingAllowance() throws Exception {
        for (int hour = 8; hour < 13; hour++) {
            bookings.book(firstUser, "SHARED-001", date.atTime(hour, 0));
        }

        var cancelled = bookings.cancel(firstUser, "SHARED-001", date.atTime(8, 0));

        assertEquals("SHARED-001", cancelled.bayId());
        assertEquals(date.atTime(8, 0), cancelled.start());
        assertEquals("student@example.com", cancelled.email());
        assertEquals(4, bookings.findByUsername(firstUser).size());
        assertTrue(bookings.availableSlots(secondUser, "SHARED-001", date)
                .contains(date.atTime(8, 0)));
        bookings.book(secondUser, "SHARED-001", date.atTime(8, 0));
        bookings.book(firstUser, "SHARED-002", date.atTime(13, 0));
        assertEquals(5, bookings.findByUsername(firstUser).size());
    }

    @Test
    public void userCannotCancelAnotherAccountsBooking() throws Exception {
        var start = date.atTime(8, 0);
        bookings.book(firstUser, "SHARED-001", start);

        assertThrows(SQLException.class, () ->
                bookings.cancel(secondUser, "SHARED-001", start));

        assertEquals(1, bookings.findByUsername(firstUser).size());
        assertFalse(bookings.availableSlots(secondUser, "SHARED-001", date).contains(start));
    }

    @Test
    public void cancellingTheSameBookingTwiceIsRejected() throws Exception {
        var start = date.atTime(8, 0);
        bookings.book(firstUser, "SHARED-001", start);
        bookings.cancel(firstUser, "SHARED-001", start);

        assertThrows(SQLException.class, () ->
                bookings.cancel(firstUser, "SHARED-001", start));
        assertTrue(bookings.findByUsername(firstUser).isEmpty());
    }

    private boolean attemptLimitedBooking(CountDownLatch start,
                                         java.time.LocalDateTime slot) throws Exception {
        start.await();
        try {
            bookings.book(firstUser, "SHARED-001", slot);
            return true;
        } catch (SQLException error) {
            if (error.getMessage().contains("maximum of 5")) return false;
            throw error;
        }
    }

    private boolean attemptBooking(CountDownLatch start, String username,
                                  java.time.LocalDateTime slot) throws Exception {
        start.await();
        try {
            bookings.book(username, "SHARED-001", slot);
            return true;
        } catch (SQLException conflict) {
            if ("23000".equals(conflict.getSQLState())) return false;
            throw conflict;
        }
    }
}
