package test;

import ie.tus.carpark.AdminBookingRepository;
import ie.tus.carpark.BookingRepository;
import ie.tus.carpark.BookingConfirmationEmail;
import ie.tus.carpark.Database;
import ie.tus.carpark.PasswordUtil;
import ie.tus.carpark.UserRepository;
import java.sql.SQLException;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class AdminBookingRepositoryTest {
    private final Clock clock = Clock.fixed(
            Instant.parse("2090-01-01T07:00:00Z"), ZoneId.of("Europe/Dublin"));
    private final BookingRepository bookings = new BookingRepository(clock);
    private final AdminBookingRepository adminBookings = new AdminBookingRepository(clock);
    private final LocalDate date = LocalDate.of(2091, 1, 1).plusDays(
            java.util.concurrent.ThreadLocalRandom.current().nextInt(36500));
    private String admin;
    private String student;
    private String staff;

    @Before
    public void createAccounts() throws Exception {
        String password = System.getenv("MYSQL_APP_PASSWORD");
        assumeTrue(password != null && !password.isBlank());
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        admin = "adm_" + suffix;
        student = "ast_" + suffix;
        staff = "asf_" + suffix;
        String hash = PasswordUtil.hashPassword("test-password-123".toCharArray());
        UserRepository.register(admin, hash, "admin", admin + "@example.com");
        UserRepository.register(student, hash, "student", student + "@example.com");
        UserRepository.register(staff, hash, "staff", staff + "@example.com");
    }

    @After
    public void removeAccounts() throws SQLException {
        if (admin == null) return;
        try (var connection = Database.getConnection()) {
            for (String table : new String[] {"parking_bookings", "users"}) {
                try (var statement = connection.prepareStatement(
                        "DELETE FROM " + table + " WHERE username IN (?, ?, ?)")) {
                    statement.setString(1, admin);
                    statement.setString(2, student);
                    statement.setString(3, staff);
                    statement.executeUpdate();
                }
            }
        }
    }

    @Test
    public void adminSeesAllBookingsAndCanSearchByUsernameOrEmail() throws Exception {
        bookings.book(student, "SHARED-001", date.atTime(8, 0));
        bookings.book(staff, "SHARED-002", date.atTime(9, 0));

        var all = adminBookings.search(admin, "");
        assertTrue(all.stream().anyMatch(row -> row.username().equals(student)));
        assertTrue(all.stream().anyMatch(row -> row.username().equals(staff)));
        var byUsername = adminBookings.search(admin, student);
        assertEquals(1, byUsername.size());
        assertEquals(student, byUsername.get(0).username());
        var byEmail = adminBookings.search(admin, staff + "@example.com");
        assertEquals(1, byEmail.size());
        assertEquals(staff, byEmail.get(0).username());
    }

    @Test
    public void nonAdminCannotViewAssignOrCancelOtherUsersBookings() throws Exception {
        var start = date.atTime(8, 0);
        bookings.book(student, "SHARED-001", start);
        assertThrows(SQLException.class, () -> adminBookings.search(student, ""));
        assertThrows(SQLException.class, () ->
                adminBookings.assign(student, staff, "SHARED-002", start));
        assertThrows(SQLException.class, () ->
                adminBookings.cancel(staff, student, "SHARED-001", start));
        assertEquals(1, bookings.findByUsername(student).size());
    }

    @Test
    public void cancellationEmailGoesToTheBookingOwner() throws Exception {
        var start = date.atTime(8, 0);
        bookings.book(student, "SHARED-001", start);

        var cancelled = adminBookings.cancel(admin, student, "SHARED-001", start);
        var sent = new AtomicReference<BookingConfirmationEmail.Message>();
        new BookingConfirmationEmail(sent::set).sendCancellation(cancelled);

        assertTrue(bookings.findByUsername(student).isEmpty());
        assertTrue(bookings.availableSlots(staff, "SHARED-001", date).contains(start));
        assertEquals(student + "@example.com", sent.get().to());
        assertTrue(sent.get().body().contains("SHARED-001"));
        assertTrue(sent.get().body().toLowerCase().contains("cancelled"));
    }

    @Test
    public void assignmentUsesTheTargetAccountsRoleAndRejectsConflictingBookings() throws Exception {
        var start = date.atTime(8, 0);
        var assigned = adminBookings.assign(admin, student, "SHARED-001", start);
        assertEquals(student + "@example.com", assigned.email());
        assertEquals(1, bookings.findByUsername(student).size());
        assertThrows(SQLException.class, () ->
                adminBookings.assign(admin, staff, "SHARED-001", start));
        assertThrows(SQLException.class, () ->
                adminBookings.assign(admin, student, "STAFF-001", start.plusHours(1)));
    }

    @Test
    public void assignmentHonoursTheTargetUsersFiveBookingLimit() throws Exception {
        for (int hour = 8; hour < 13; hour++) {
            bookings.book(student, "SHARED-001", date.atTime(hour, 0));
        }
        assertThrows(SQLException.class, () ->
                adminBookings.assign(admin, student, "SHARED-002", date.atTime(13, 0)));
        assertEquals(5, bookings.findByUsername(student).size());
    }
    @Test
    public void simultaneousAdminAssignmentsCannotExceedFiveBookings() throws Exception {
        for (int hour = 8; hour < 12; hour++) {
            bookings.book(student, "SHARED-001", date.atTime(hour, 0));
        }
        var start = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> attemptAssignment(start, date.atTime(12, 0)));
            var second = executor.submit(() -> attemptAssignment(start, date.atTime(13, 0)));
            start.countDown();
            assertEquals(1, (first.get() ? 1 : 0) + (second.get() ? 1 : 0));
            assertEquals(5, bookings.findByUsername(student).size());
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean attemptAssignment(java.util.concurrent.CountDownLatch start,
                                      LocalDateTime slot) throws Exception {
        start.await();
        try {
            adminBookings.assign(admin, student, "SHARED-001", slot);
            return true;
        } catch (SQLException error) {
            if (error.getMessage().contains("maximum of 5")) return false;
            throw error;
        }
    }
}