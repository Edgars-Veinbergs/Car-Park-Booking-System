package ie.tus.carpark;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;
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

    private static final Color NAVY = new Color(22, 43, 65);
    private static final Color MUTED = new Color(91, 108, 126);
    private static final Color OUTLINE = new Color(212, 221, 231);
    private static final Color ERROR = new Color(172, 42, 52);
    private static final Font BODY_FONT = new Font("Segoe UI", Font.PLAIN, 14);
    private final JLabel emailHint = new JLabel("Add a contact email to this reservation.");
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

        JPanel heading = new JPanel(new BorderLayout(0, 7));
        heading.setOpaque(false);
        JLabel title = new JLabel("Reserve a parking bay");
        title.setFont(BODY_FONT.deriveFont(Font.BOLD, 25f));
        title.setForeground(NAVY);
        JLabel location = new JLabel(bayId + "  |  TUS Athlone");
        location.setFont(BODY_FONT);
        location.setForeground(MUTED);
        heading.add(title, BorderLayout.NORTH);
        heading.add(location, BorderLayout.SOUTH);

        JLabel dateLabel = fieldLabel("Booking date", date);
        date.setFont(BODY_FONT);
        date.setBorder(BorderFactory.createLineBorder(OUTLINE));
        date.setPreferredSize(new Dimension(420, 42));
        editor.getTextField().setFont(BODY_FONT);
        editor.getTextField().setForeground(NAVY);
        editor.getTextField().setBackground(Color.WHITE);
        editor.getTextField().setBorder(BorderFactory.createEmptyBorder(7, 11, 7, 11));

        JPanel dateField = new JPanel(new BorderLayout(0, 8));
        dateField.setOpaque(false);
        dateField.add(dateLabel, BorderLayout.NORTH);
        dateField.add(date, BorderLayout.CENTER);

        // Keep the existing time picker and its listeners inside the new form.
        Component[] hourControls = hours.getComponents();
        hours.removeAll();
        hours.setLayout(new BorderLayout(0, 8));
        hours.setOpaque(false);
        JLabel hourLabel = (JLabel) hourControls[0];
        hourLabel.setFont(BODY_FONT.deriveFont(Font.BOLD, 13f));
        hourLabel.setForeground(NAVY);
        JComboBox<?> hourChoices = (JComboBox<?>) hourControls[1];
        hourChoices.setFont(BODY_FONT);
        hourChoices.setForeground(NAVY);
        hourChoices.setBackground(Color.WHITE);
        hourChoices.setBorder(BorderFactory.createLineBorder(OUTLINE));
        hourChoices.setPreferredSize(new Dimension(420, 42));
        hours.add(hourLabel, BorderLayout.NORTH);
        hours.add(hourChoices, BorderLayout.CENTER);

        JLabel emailLabel = fieldLabel("Email (optional)", email);
        email.setFont(BODY_FONT);
        email.setForeground(NAVY);
        email.setCaretColor(NAVY);
        email.setBackground(Color.WHITE);
        email.setBorder(inputBorder(OUTLINE));
        emailHint.setFont(BODY_FONT.deriveFont(12f));
        emailHint.setForeground(MUTED);
        JPanel emailField = new JPanel(new BorderLayout(0, 8));
        emailField.setOpaque(false);
        emailField.add(emailLabel, BorderLayout.NORTH);
        emailField.add(email, BorderLayout.CENTER);
        emailField.add(emailHint, BorderLayout.SOUTH);

        JPanel fields = new JPanel();
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        fields.setOpaque(false);
        dateField.setAlignmentX(Component.LEFT_ALIGNMENT);
        hours.setAlignmentX(Component.LEFT_ALIGNMENT);
        emailField.setAlignmentX(Component.LEFT_ALIGNMENT);
        fields.add(dateField);
        fields.add(Box.createVerticalStrut(20));
        fields.add(hours);
        fields.add(Box.createVerticalStrut(20));
        fields.add(emailField);

        JPanel card = new JPanel(new BorderLayout(0, 18));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(OUTLINE, 1, true),
                BorderFactory.createEmptyBorder(22, 22, 22, 22)));
        JLabel openingHours = new JLabel("Hourly reservations  /  08:00 - 18:00");
        openingHours.setFont(BODY_FONT.deriveFont(12f));
        openingHours.setForeground(MUTED);
        card.add(openingHours, BorderLayout.NORTH);
        card.add(fields, BorderLayout.CENTER);

        status.setFont(BODY_FONT.deriveFont(12f));
        status.setForeground(MUTED);
        styleButton(cancel, false);
        styleButton(book, true);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 10, 0));
        buttons.setOpaque(false);
        buttons.add(cancel);
        buttons.add(book);
        JPanel footer = new JPanel(new BorderLayout(0, 14));
        footer.setOpaque(false);
        footer.add(status, BorderLayout.NORTH);
        footer.add(buttons, BorderLayout.SOUTH);

        JPanel body = new JPanel(new BorderLayout(0, 22));
        body.setBackground(new Color(245, 248, 251));
        body.setBorder(BorderFactory.createEmptyBorder(26, 26, 24, 26));
        body.add(heading, BorderLayout.NORTH);
        body.add(card, BorderLayout.CENTER);
        body.add(footer, BorderLayout.SOUTH);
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
        updateBookButton();
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);
    }

    private static JLabel fieldLabel(String text, Component control) {
        JLabel label = new JLabel(text);
        label.setLabelFor(control);
        label.setFont(BODY_FONT.deriveFont(Font.BOLD, 13f));
        label.setForeground(NAVY);
        return label;
    }

    private static Border inputBorder(Color color) {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(color),
                BorderFactory.createEmptyBorder(10, 12, 10, 12));
    }

    private static void styleButton(JButton button, boolean primary) {
        button.setUI(new BasicButtonUI());
        button.setFont(BODY_FONT.deriveFont(Font.BOLD, 13f));
        button.setBackground(primary ? NAVY : Color.WHITE);
        button.setForeground(primary ? Color.WHITE : NAVY);
        button.setOpaque(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? NAVY : OUTLINE),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)));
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
        book.setBackground(book.isEnabled() ? NAVY : new Color(221, 228, 236));
        book.setForeground(book.isEnabled() ? Color.WHITE : MUTED);
        email.setBorder(inputBorder(validEmail ? OUTLINE : ERROR));
        emailHint.setForeground(validEmail ? MUTED : ERROR);
        emailHint.setText(validEmail ? "Add a contact email to this reservation."
                : "Enter a valid email address, or leave this field blank.");
        email.setToolTipText(validEmail ? null : "Enter an email such as student@example.com");
    }
}
