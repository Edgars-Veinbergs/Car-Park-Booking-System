package ie.tus.carpark;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

public final class BookingDialog extends JDialog {
    public record Request(String bayId, LocalDateTime slot, String email) {}

    private final String bayId;
    private final JSpinner date = new JSpinner(new SpinnerDateModel());
    private final JTextField email = new JTextField(25);
    private final JButton book = new JButton("Book selected hour");
    private final JButton cancel = new JButton("Cancel");
    private final JLabel status = new JLabel("Choose an available hour.");
    private final ParkingSlotPicker hours;
    private LocalDateTime selectedSlot;
    private boolean booking;

    public BookingDialog(JFrame owner, String bayId, LocalDate initialDate,
                         Consumer<LocalDate> onDateChanged, Consumer<Request> onBook) {
        super(owner, "Book " + bayId, true);
        this.bayId = Objects.requireNonNull(bayId);
        Objects.requireNonNull(onDateChanged);
        Objects.requireNonNull(onBook);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        date.setValue(Date.from(initialDate.atTime(12, 0)
                .atZone(BookingRepository.CAMPUS_ZONE).toInstant()));
        JSpinner.DateEditor editor = new JSpinner.DateEditor(date, "yyyy-MM-dd");
        editor.getFormat().setTimeZone(java.util.TimeZone.getTimeZone(BookingRepository.CAMPUS_ZONE));
        editor.getFormat().setLenient(false);
        date.setEditor(editor);
        hours = new ParkingSlotPicker(slot -> {
            selectedSlot = slot;
            updateBookButton();
        });

        JPanel fields = new JPanel(new GridLayout(0, 2, 8, 8));
        JLabel dateLabel = new JLabel("Booking date");
        dateLabel.setLabelFor(date);
        JLabel emailLabel = new JLabel("Email (optional)");
        emailLabel.setLabelFor(email);
        fields.add(new JLabel("Parking bay"));
        fields.add(new JLabel(bayId));
        fields.add(dateLabel);
        fields.add(date);
        fields.add(emailLabel);
        fields.add(email);
        JPanel form = new JPanel(new BorderLayout(0, 8));
        form.add(fields, BorderLayout.NORTH);
        form.add(hours, BorderLayout.CENTER);
        form.add(status, BorderLayout.SOUTH);
        JPanel buttons = new JPanel();
        buttons.add(cancel);
        buttons.add(book);
        JPanel body = new JPanel(new BorderLayout(0, 10));
        body.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        body.add(form, BorderLayout.CENTER);
        body.add(buttons, BorderLayout.SOUTH);
        setContentPane(body);
        book.setEnabled(false);
        book.addActionListener(event -> {
            if (book.isEnabled()) {
                onBook.accept(new Request(this.bayId, selectedSlot,
                        BookingRepository.normalizeEmail(email.getText())));
            }
        });
        cancel.addActionListener(event -> dispose());
        email.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { updateBookButton(); }
            @Override public void removeUpdate(DocumentEvent event) { updateBookButton(); }
            @Override public void changedUpdate(DocumentEvent event) { updateBookButton(); }
        });
        date.addChangeListener(event -> {
            setAvailableSlots(List.of());
            status.setText("Checking available hours...");
            onDateChanged.accept(selectedDate());
        });
        pack();
        setLocationRelativeTo(owner);
    }

    public void setAvailableSlots(List<LocalDateTime> available) {
        selectedSlot = null;
        hours.setAvailableSlots(available);
        status.setText(available.isEmpty()
                ? "No available hours for this date." : "Choose an available hour.");
        updateBookButton();
    }

    void showAvailabilityError() {
        setAvailableSlots(List.of());
        status.setText("Could not load hours. Change the date to retry.");
    }

    void setBookingInProgress(boolean busy) {
        booking = busy;
        date.setEnabled(!busy);
        email.setEnabled(!busy);
        cancel.setEnabled(!busy);
        setDefaultCloseOperation(busy ? DO_NOTHING_ON_CLOSE : DISPOSE_ON_CLOSE);
        status.setText(busy ? "Saving your booking..." : "Choose an available hour.");
        updateBookButton();
    }

    void advanceDate(LocalDate earliest) {
        if (!booking && selectedDate().isBefore(earliest)) {
            date.setValue(Date.from(earliest.atTime(12, 0)
                    .atZone(BookingRepository.CAMPUS_ZONE).toInstant()));
        }
    }

    private LocalDate selectedDate() {
        return ((Date) date.getValue()).toInstant()
                .atZone(BookingRepository.CAMPUS_ZONE).toLocalDate();
    }

    private void updateBookButton() {
        boolean validEmail;
        try {
            BookingRepository.normalizeEmail(email.getText());
            validEmail = true;
        } catch (IllegalArgumentException invalid) {
            validEmail = false;
        }
        book.setEnabled(!booking && selectedSlot != null && validEmail);
        email.setToolTipText(validEmail ? null : "Enter an email such as student@example.com");
    }
}
