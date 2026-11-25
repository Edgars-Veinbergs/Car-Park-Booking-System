package test;

import ie.tus.carpark.ParkingMapPanel;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class ParkingMapOccupancyTest {
    @Test
    public void bayDisplaysGreenYellowOrangeAndRed() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SampleBay bay = readFirstBay();
            ParkingMapPanel panel = createPanel();

            assertBayColor(panel, bay, 0, Color.GREEN);
            assertBayColor(panel, bay, 1, Color.YELLOW);
            assertBayColor(panel, bay, 8, Color.ORANGE);
            assertBayColor(panel, bay, 10, Color.RED);
        });
    }

    @Test
    public void refreshedBookingsReplaceThePreviousDay() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            SampleBay bay = readFirstBay();
            ParkingMapPanel panel = createPanel();
            assertBayColor(panel, bay, 10, Color.RED);

            panel.setBayOccupancy(Map.of(), 10);

            assertEquals(Color.GREEN.getRGB(), renderedColor(panel, bay));
        });
    }

    private static ParkingMapPanel createPanel() {
        var panel = new ParkingMapPanel(new BufferedImage(
                4800, 3250, BufferedImage.TYPE_INT_RGB), point -> {});
        panel.setSize(1200, 813);
        return panel;
    }

    private static void assertBayColor(
            ParkingMapPanel panel, SampleBay bay, int booked, Color expected) {
        panel.setBayOccupancy(Map.of(bay.id(), booked), 10);
        assertEquals(expected.getRGB(), renderedColor(panel, bay));
    }

    private static int renderedColor(ParkingMapPanel panel, SampleBay bay) {
        var image = new BufferedImage(1200, 813, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }
        // The map initially renders at 25 percent of its original dimensions.
        return image.getRGB((int) Math.round(bay.x() * 0.25),
                (int) Math.round(bay.y() * 0.25));
    }

    private static SampleBay readFirstBay() {
        var stream = ParkingMapPanel.class.getResourceAsStream("/parking-bays.csv");
        assertNotNull(stream);
        try (var reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String[] values = reader.readLine().split(",");
            double x = 0;
            double y = 0;
            int corners = (values.length - 1) / 2;
            for (int i = 1; i < values.length; i += 2) {
                x += Double.parseDouble(values[i]);
                y += Double.parseDouble(values[i + 1]);
            }
            return new SampleBay(values[0], x / corners, y / corners);
        } catch (Exception e) {
            throw new AssertionError("Could not read the sample bay", e);
        }
    }

    private record SampleBay(String id, double x, double y) {}
}
