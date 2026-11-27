package test;

import ie.tus.carpark.BookingConfirmationEmail;
import ie.tus.carpark.BookingRepository;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class BookingConfirmationEmailTest {
    @Test
    public void confirmationContainsRecipientAndReservationDetails() throws Exception {
        var sent = new AtomicReference<BookingConfirmationEmail.Message>();
        var email = new BookingConfirmationEmail(sent::set);
        var booking = new BookingRepository.Booking("SHARED-001",
                LocalDateTime.of(2026, 12, 10, 8, 0), "student@example.com");

        email.send(booking);

        assertNotNull(sent.get());
        assertEquals("student@example.com", sent.get().to());
        assertTrue(sent.get().subject().toLowerCase().contains("confirmation"));
        assertTrue(sent.get().body().contains("TUS Athlone"));
        assertTrue(sent.get().body().contains("SHARED-001"));
        assertTrue(sent.get().body().contains("2026-12-10"));
        assertTrue(sent.get().body().contains("08:00"));
        assertTrue(sent.get().body().contains("09:00"));
    }

    @Test
    public void emailFailureIsReportedToTheCaller() {
        var email = new BookingConfirmationEmail(message -> {
            throw new java.io.IOException("SMTP unavailable");
        });
        var booking = new BookingRepository.Booking("SHARED-001",
                LocalDateTime.of(2026, 12, 10, 8, 0), "student@example.com");

        assertThrows(java.io.IOException.class, () -> email.send(booking));
    }
    @Test
    public void cancellationEmailContainsRecipientAndCancelledBookingDetails() throws Exception {
        var sent = new AtomicReference<BookingConfirmationEmail.Message>();
        var email = new BookingConfirmationEmail(sent::set);
        var booking = new BookingRepository.Booking("SHARED-001",
                LocalDateTime.of(2026, 12, 10, 8, 0), "student@example.com");

        email.sendCancellation(booking);

        assertNotNull(sent.get());
        assertEquals("student@example.com", sent.get().to());
        assertTrue(sent.get().subject().toLowerCase().contains("cancellation"));
        assertTrue(sent.get().body().toLowerCase().contains("cancelled"));
        assertTrue(sent.get().body().contains("TUS Athlone"));
        assertTrue(sent.get().body().contains("SHARED-001"));
        assertTrue(sent.get().body().contains("2026-12-10"));
        assertTrue(sent.get().body().contains("08:00"));
        assertTrue(sent.get().body().contains("09:00"));
    }

    @Test
    public void cancellationEmailReportsDeliveryFailure() {
        var email = new BookingConfirmationEmail(message -> {
            throw new java.io.IOException("SMTP unavailable");
        });
        var booking = new BookingRepository.Booking("SHARED-001",
                LocalDateTime.of(2026, 12, 10, 8, 0), "student@example.com");

        assertThrows(java.io.IOException.class, () -> email.sendCancellation(booking));
    }
}