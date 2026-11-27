package test;

import ie.tus.carpark.CarParkUI;
import ie.tus.carpark.ParkingSlotPicker;
import javax.swing.JSpinner;
import javax.swing.SpinnerDateModel;
import java.time.LocalDate;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import javax.swing.JTabbedPane;
import java.util.function.Supplier;
import java.time.ZoneId;
import java.util.Date;
import java.awt.Component;
import java.awt.Container;
import java.awt.Window;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

public class CarParkUITest {
    @Test
    public void buildingPickerListsCampusBuildings() throws Exception {
        withUI(ui -> {
            JComboBox<?> buildings = findComponent(ui.getContentPane(), JComboBox.class, combo -> true);
            assertNotNull(buildings);
            assertEquals("Choose a building", buildings.getSelectedItem());

            List<String> names = IntStream.range(1, buildings.getItemCount())
                    .mapToObj(index -> buildings.getItemAt(index).toString())
                    .toList();

            assertTrue(names.contains("Main Building"));
            assertTrue(names.contains("International Arena"));
            assertTrue(names.contains("Trades / McCarricks Building"));
        });
    }

    @Test
    public void findParkingIsDisabledBeforeLogin() throws Exception {
        withUI(ui -> {
            JButton button = findComponent(ui.getContentPane(), JButton.class,
                    candidate -> "Find parking".equals(candidate.getText()));
            assertNotNull(button);
            assertEquals("Find parking", button.getText());
            assertFalse(button.isEnabled());
        });
    }

    @Test
    public void mapDateIsDisplayedAndHourlyBookingUsesAPopup() throws Exception {
        withUI(ui -> {
            JSpinner date = findComponent(ui.getContentPane(), JSpinner.class,
                    spinner -> spinner.getModel() instanceof SpinnerDateModel);
            assertNotNull("Booking date must be present", date);
            assertTrue("Booking date must be visible", date.isShowing());
            LocalDate shownDate = ((Date) date.getValue()).toInstant()
                    .atZone(ZoneId.of("Europe/Dublin")).toLocalDate();
            LocalDate expected = LocalDate.now(ZoneId.of("Europe/Dublin"));
            if (!LocalTime.now(ZoneId.of("Europe/Dublin")).isBefore(LocalTime.of(18, 0))) {
                expected = expected.plusDays(1);
            }
            assertEquals(expected, shownDate);

            assertNull("Hourly selection belongs in the booking popup",
                    findComponent(ui.getContentPane(), ParkingSlotPicker.class, picker -> true));
            assertNull("Booking confirmation belongs in the booking popup",
                    findComponent(ui.getContentPane(), JButton.class,
                            button -> "Book selected hour".equals(button.getText())));
        });
    }

    @Test
    public void myBookingsHasItsOwnTab() throws Exception {
        withUI(ui -> {
            JTabbedPane tabs = findComponent(ui.getContentPane(), JTabbedPane.class, pane -> true);
            assertNotNull("Bookings must have a separate tab", tabs);
            assertTrue(tabs.indexOfTab("My bookings") >= 0);
        });
    }

    @Test
    public void startupUsesTomorrowOnceCollegeCloses() throws Exception {
        Clock afterClosing = Clock.fixed(
                Instant.parse("2026-12-01T18:00:00Z"), ZoneId.of("Europe/Dublin"));
        withUI(() -> new CarParkUI(afterClosing), ui ->
                assertEquals(LocalDate.of(2026, 12, 2), bookingDate(ui)));
    }

    @Test
    public void startupKeepsTodayBeforeClosing() throws Exception {
        Clock beforeClosing = Clock.fixed(
                Instant.parse("2026-12-01T17:59:00Z"), ZoneId.of("Europe/Dublin"));
        withUI(() -> new CarParkUI(beforeClosing), ui ->
                assertEquals(LocalDate.of(2026, 12, 1), bookingDate(ui)));
    }

    @Test
    public void cancelSelectedBookingRequiresASelectionAndLogin() throws Exception {
        withUI(ui -> {
            JTabbedPane tabs = findComponent(ui.getContentPane(), JTabbedPane.class, pane -> true);
            assertNotNull(tabs);
            tabs.setSelectedIndex(tabs.indexOfTab("My bookings"));

            JButton cancel = findComponent(ui.getContentPane(), JButton.class,
                    button -> "Cancel selected booking".equals(button.getText()));
            assertNotNull("My bookings needs a cancellation action", cancel);
            assertTrue(cancel.isShowing());
            assertFalse(cancel.isEnabled());
        });
    }

    @Test
    public void adminBookingsTabIsHiddenBeforeLogin() throws Exception {
        withUI(ui -> {
            JTabbedPane tabs = findComponent(ui.getContentPane(), JTabbedPane.class, pane -> true);
            assertNotNull(tabs);
            assertEquals(-1, tabs.indexOfTab("Admin bookings"));
        });
    }

    private static LocalDate bookingDate(CarParkUI ui) {
        JSpinner spinner = findComponent(ui.getContentPane(), JSpinner.class,
                value -> value.getModel() instanceof SpinnerDateModel);
        assertNotNull(spinner);
        return ((Date) spinner.getValue()).toInstant()
                .atZone(ZoneId.of("Europe/Dublin")).toLocalDate();
    }

    private static void withUI(Consumer<CarParkUI> check) throws Exception {
        withUI(CarParkUI::new, check);
    }

    private static void withUI(Supplier<CarParkUI> create, Consumer<CarParkUI> check)
            throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<Window> existing = Arrays.asList(Window.getWindows());
            try {
                check.accept(create.get());
            } finally {
                for (Window window : Window.getWindows()) {
                    if (!existing.contains(window)) {
                        window.dispose();
                    }
                }
            }
        });
    }

    private static <T extends Component> T findComponent(
            Container container, Class<T> type, Predicate<T> matches) {
        for (Component child : container.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container nested) {
                T match = findComponent(nested, type, matches);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }
}
