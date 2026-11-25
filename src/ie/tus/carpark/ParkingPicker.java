package ie.tus.carpark;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingWorker;

final class ParkingPicker extends JDialog {
    private final JComboBox<String> bays = new JComboBox<>();
    private final JLabel status = new JLabel("Choose a campus building.");
    private SwingWorker<List<String>, Void> lookup;

    ParkingPicker(JFrame owner, JComboBox<Object> buildings,
                  Function<Object, List<String>> nearbyBays, String username, java.time.LocalDate date,
                  Consumer<String> onBaySelected) {
        super(owner, "Find parking by building", true);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        buildings.setPreferredSize(null);
        bays.setPrototypeDisplayValue("Choose a parking bay");
        bays.addItem("Choose a parking bay");
        bays.setEnabled(false);

        JLabel buildingLabel = new JLabel("Building");
        buildingLabel.setLabelFor(buildings);
        JLabel bayLabel = new JLabel("Parking bay");
        bayLabel.setLabelFor(bays);
        JPanel fields = new JPanel(new GridLayout(2, 2, 8, 8));
        fields.add(buildingLabel);
        fields.add(buildings);
        fields.add(bayLabel);
        fields.add(bays);

        JPanel body = new JPanel(new BorderLayout(0, 12));
        body.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        body.add(fields, BorderLayout.CENTER);
        body.add(status, BorderLayout.SOUTH);
        setContentPane(body);

        buildings.addActionListener(event -> {
            if (lookup != null) {
                lookup.cancel(true);
                lookup = null;
            }
            bays.setEnabled(false);
            bays.removeAllItems();
            bays.addItem("Choose a parking bay");

            if (buildings.getSelectedIndex() <= 0) {
                status.setText("Choose a campus building.");
                return;
            }

            List<String> candidates = nearbyBays.apply(buildings.getSelectedItem());
            status.setText("Checking nearby bays...");
            lookup = new SwingWorker<>() {
                @Override
                protected List<String> doInBackground() throws Exception {
                    return new BookingRepository().availableBays(username, candidates, date);
                }

                @Override
                protected void done() {
                    if (lookup != this || !isDisplayable()) return;
                    lookup = null;
                    try {
                        List<String> available = get();
                        for (String id : available) bays.addItem(id);
                        bays.setEnabled(!available.isEmpty());
                        status.setText(available.isEmpty()
                                ? "No available bays among the closest parking spots."
                                : "Choose a bay to locate it on the map.");
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        status.setText("Availability check interrupted.");
                    } catch (ExecutionException e) {
                        status.setText("Database error. Choose a building to retry.");
                        e.getCause().printStackTrace();
                    }
                }
            };
            lookup.execute();
        });

        bays.addActionListener(event -> {
            if (bays.isEnabled() && bays.getSelectedIndex() > 0) {
                String bayId = (String) bays.getSelectedItem();
                dispose();
                onBaySelected.accept(bayId);
            }
        });

        pack();
        setSize(Math.max(470, getWidth()), getHeight());
        setLocationRelativeTo(owner);
    }

    @Override
    public void dispose() {
        if (lookup != null) {
            lookup.cancel(true);
            lookup = null;
        }
        super.dispose();
    }
}
