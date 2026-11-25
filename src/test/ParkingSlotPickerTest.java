package test;

import ie.tus.carpark.ParkingSlotPicker;
import java.awt.Component;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ParkingSlotPickerTest {
    private final LocalDateTime firstSlot = LocalDateTime.of(2026, 12, 1, 8, 0);

    @Test
    public void listsOnlyTheSuppliedAvailableSlots() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var picker = new ParkingSlotPicker(slot -> {});
            var available = List.of(firstSlot, firstSlot.plusHours(2));
            picker.setAvailableSlots(available);

            JComboBox<?> dropdown = findDropdown(picker);
            assertTrue(dropdown.isEnabled());
            assertEquals(3, dropdown.getItemCount());
            assertEquals(available.get(0), dropdown.getItemAt(1));
            assertEquals(available.get(1), dropdown.getItemAt(2));
            assertEquals(0, dropdown.getSelectedIndex());
        });
    }

    @Test
    public void choosingSlotNotifiesTheMainUi() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var chosen = new AtomicReference<LocalDateTime>();
            var picker = new ParkingSlotPicker(chosen::set);
            picker.setAvailableSlots(List.of(firstSlot));
            assertNull(chosen.get());

            findDropdown(picker).setSelectedIndex(1);

            assertEquals(firstSlot, chosen.get());
        });
    }

    @Test
    public void fullyBookedBayDisablesSelectionAndClearsPreviousChoice() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var chosen = new AtomicReference<LocalDateTime>();
            var picker = new ParkingSlotPicker(chosen::set);
            picker.setAvailableSlots(List.of(firstSlot));
            JComboBox<?> dropdown = findDropdown(picker);
            dropdown.setSelectedIndex(1);
            assertEquals(firstSlot, chosen.get());

            picker.setAvailableSlots(List.of());

            assertFalse(dropdown.isEnabled());
            assertEquals(1, dropdown.getItemCount());
            assertEquals(0, dropdown.getSelectedIndex());
            assertNull(chosen.get());
        });
    }

    private static JComboBox<?> findDropdown(ParkingSlotPicker picker) {
        for (Component component : picker.getComponents()) {
            if (component instanceof JComboBox<?> dropdown) {
                return dropdown;
            }
        }
        assertNotNull("The time slot dropdown must be present", null);
        return null;
    }
}
