package test;

import ie.tus.carpark.CarParkUI;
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

    private static void withUI(Consumer<CarParkUI> check) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            List<Window> existing = Arrays.asList(Window.getWindows());
            try {
                check.accept(new CarParkUI());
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
