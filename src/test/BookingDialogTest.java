package test;

import ie.tus.carpark.BookingDialog;
import ie.tus.carpark.ParkingSlotPicker;
import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BookingDialogTest {
    private final LocalDate date = LocalDate.of(2026, 12, 10);

    @Test
    public void bookingPopupContainsDateAndHoursWithoutAnEmailTextbox() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            BookingDialog dialog = new BookingDialog(null, "SHARED-001", date,
                    changedDate -> {}, request -> {});
            try {
                assertNotNull(find(dialog.getContentPane(), JSpinner.class));
                assertNotNull(find(dialog.getContentPane(), ParkingSlotPicker.class));
                assertNull(find(dialog.getContentPane(), JLabel.class,
                        label -> "Email (optional)".equals(label.getText())));
                assertFalse(bookButton(dialog).isEnabled());
            } finally {
                dialog.dispose();
            }
        });
    }

    @Test
    public void chosenHourIsPassedToBookingHandler() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var result = new AtomicReference<BookingDialog.Request>();
            BookingDialog dialog = new BookingDialog(null, "SHARED-001", date,
                    changedDate -> {}, result::set);
            try {
                dialog.setAvailableSlots(List.of(date.atTime(8, 0)));
                find(find(dialog.getContentPane(), ParkingSlotPicker.class),
                        JComboBox.class).setSelectedIndex(1);

                assertTrue(bookButton(dialog).isEnabled());
                bookButton(dialog).doClick();

                assertNotNull(result.get());
                assertEquals("SHARED-001", result.get().bayId());
                assertEquals(date.atTime(8, 0), result.get().slot());

            } finally {
                dialog.dispose();
            }
        });
    }

    @Test
    public void bookingDoesNotRequireTypingAnEmail() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            BookingDialog dialog = new BookingDialog(null, "SHARED-001", date,
                    changedDate -> {}, request -> {});
            try {
                dialog.setAvailableSlots(List.of(date.atTime(8, 0)));
                find(find(dialog.getContentPane(), ParkingSlotPicker.class),
                        JComboBox.class).setSelectedIndex(1);
                assertTrue(bookButton(dialog).isEnabled());
            } finally {
                dialog.dispose();
            }
        });
    }
    private static JButton bookButton(BookingDialog dialog) {
        return find(dialog.getContentPane(), JButton.class,
                button -> "Book selected hour".equals(button.getText()));
    }

    private static <T extends Component> T find(Container parent, Class<T> type) {
        return find(parent, type, value -> true);
    }

    private static <T extends Component> T find(Container parent, Class<T> type,
                                               java.util.function.Predicate<T> matches) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container nested) {
                T result = find(nested, type, matches);
                if (result != null) return result;
            }
        }
        return null;
    }
}
