package ie.tus.carpark;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Objects;
import java.util.Properties;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

public final class BookingConfirmationEmail {
    public record Message(String to, String subject, String body) {}

    @FunctionalInterface
    public interface Sender {
        void send(Message message) throws Exception;
    }

    private final Sender sender;

    public BookingConfirmationEmail() {
        this(BookingConfirmationEmail::sendWithGmail);
    }

    public BookingConfirmationEmail(Sender sender) {
        this.sender = Objects.requireNonNull(sender);
    }

    public void send(BookingRepository.Booking booking) throws Exception {
        String recipient = UserRepository.normalizeRegistrationEmail(booking.email());
        DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm");
        String body = """
                Your parking booking is confirmed.

                Campus: TUS Athlone
                Parking bay: %s
                Date: %s
                Start: %s
                End: %s

                Times are shown in Europe/Dublin.
                You can view this reservation in the My bookings tab.

                TUS Athlone Car Park Booking System
                """.formatted(booking.bayId(), booking.start().toLocalDate(),
                        time.format(booking.start()), time.format(booking.end()));
        sender.send(new Message(recipient,
                "Parking booking confirmation - " + booking.bayId(), body));
    }

    private static void sendWithGmail(Message message) throws Exception {
        String username = System.getenv("GMAIL_SMTP_USERNAME");
        String password = System.getenv("GMAIL_SMTP_APP_PASSWORD");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Configure GMAIL_SMTP_USERNAME and GMAIL_SMTP_APP_PASSWORD in Eclipse.");
        }
        username = UserRepository.normalizeRegistrationEmail(username);
        Properties properties = new Properties();
        properties.setProperty("mail.smtp.auth", "true");
        properties.setProperty("mail.smtp.starttls.enable", "true");
        properties.setProperty("mail.smtp.starttls.required", "true");
        properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        properties.setProperty("mail.smtp.connectiontimeout", "10000");
        properties.setProperty("mail.smtp.timeout", "10000");
        properties.setProperty("mail.smtp.writetimeout", "10000");
        Session session = Session.getInstance(properties);
        MimeMessage email = new MimeMessage(session);
        email.setFrom(new InternetAddress(username, "TUS Athlone Parking",
                StandardCharsets.UTF_8.name()));
        email.setRecipient(jakarta.mail.Message.RecipientType.TO,
                new InternetAddress(message.to(), true));
        email.setSubject(message.subject(), StandardCharsets.UTF_8.name());
        email.setText(message.body(), StandardCharsets.UTF_8.name());
        email.setSentDate(new Date());
        try (var transport = session.getTransport("smtp")) {
            transport.connect("smtp.gmail.com", 587, username, password);
            transport.sendMessage(email, email.getAllRecipients());
        }
    }
}
