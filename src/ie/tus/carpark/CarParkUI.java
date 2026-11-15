package ie.tus.carpark;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

public class CarParkUI extends JFrame {
    private final ParkingMapPanel mapPanel;
    private final JLabel status = new JLabel("Log in to select a bay.");
    private final javax.swing.JButton findParking = new javax.swing.JButton("Find parking");
    private String username;
    private String pendingBay;
    private SwingWorker<ParkingRepository.Access, Void> bayCheck;

    public CarParkUI() {
        super("Car Park UI");
        setSize(400, 350);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        ImageIcon map = new ImageIcon(Objects.requireNonNull(
                CarParkUI.class.getResource("/Map.png"), "Missing Map.png"));
        mapPanel = new ParkingMapPanel(map.getImage(), point -> {});
        mapPanel.setBayClickListener(this::checkBaySelection);
        add(createBuildingFilter(), BorderLayout.NORTH);
        add(mapPanel, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        setVisible(true);
        new Account(this::onLoginSuccess);
    }

    private JComboBox<Object> createBuildingPicker() {
        Building[] buildings = {
            new Building("Auburn Building G", 349, 421),
            new Building("Auburn Building H", 345, 355),
            new Building("Energy Centre and Goods Inwards", 726, 474),
            new Building("Engineering and Informatics", 442, 318),
            new Building("Health Centre", 598, 494),
            new Building("Hospitality, Tourism and Leisure", 872, 632),
            new Building("International Arena", 758, 438),
            new Building("John Count McCormack Hall", 819, 559),
            new Building("Main Building", 625, 578),
            new Building("Midlands Innovation and Research Centre", 1236, 949),
            new Building("Nursing and Health Sciences", 1117, 851),
            new Building("Postgraduate Research Hub", 1207, 894),
            new Building("STEM Building", 475, 503),
            new Building("Trades / McCarricks Building", 1091, 727)
        };
        JComboBox<Object> picker = new JComboBox<>();
        picker.addItem("Choose a building");
        for (Building building : buildings) {
            picker.addItem(building);
        }
        picker.setPreferredSize(new java.awt.Dimension(195, picker.getPreferredSize().height));
        return picker;
    }

    private JPanel createBuildingFilter() {
        JComboBox<Object> picker = createBuildingPicker();
        findParking.setEnabled(false);
        findParking.addActionListener(event -> openParkingPicker());
        picker.addActionListener(event -> {
            if (picker.getSelectedItem() instanceof Building building) {
                mapPanel.focusNear(building.mapX() * 3.0, building.mapY() * 3.0);
            } else {
                mapPanel.showCampus();
            }
        });

        JLabel label = new JLabel("Building");
        label.setLabelFor(picker);
        JPanel filter = new JPanel(new FlowLayout(FlowLayout.LEADING));
        filter.add(label);
        filter.add(picker);
        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.add(filter, BorderLayout.CENTER);
        toolbar.add(findParking, BorderLayout.EAST);
        return toolbar;
    }

    private void openParkingPicker() {
        String account = username;
        new ParkingPicker(this, createBuildingPicker(), building -> {
            Building selected = (Building) building;
            return mapPanel.nearestBayIds(selected.mapX() * 3.0, selected.mapY() * 3.0);
        }, account, bayId -> selectBay(bayId, true)).setVisible(true);
    }

    private record Building(String name, int mapX, int mapY) {
        @Override public String toString() {
            return name;
        }
    }

    private void onLoginSuccess(String authenticatedUsername) {
        username = authenticatedUsername;
        findParking.setEnabled(true);
        status.setText("Click a parking bay to check availability.");
    }

    private void checkBaySelection(String bayId) {
        selectBay(bayId, false);
    }

    private void selectBay(String bayId, boolean fromPicker) {
        boolean deselect = bayId == null || !fromPicker && (bayId.equals(pendingBay)
                || bayId.equals(mapPanel.getSelectedBayId()));
        if (bayCheck != null) {
            bayCheck.cancel(true);
            bayCheck = null;
        }
        pendingBay = null;
        mapPanel.setSelectedBay(null);

        if (username == null) {
            status.setText("Log in to select a bay.");
            return;
        }
        if (deselect) {
            status.setText("Click a parking bay to check availability.");
            return;
        }

        String authenticatedUsername = username;
        pendingBay = bayId;
        status.setText("Checking " + bayId + "...");
        bayCheck = new SwingWorker<>() {
            @Override
            protected ParkingRepository.Access doInBackground() throws Exception {
                return ParkingRepository.checkAccess(authenticatedUsername, bayId);
            }

            @Override
            protected void done() {
                if (bayCheck != this) {
                    return;
                }
                bayCheck = null;
                pendingBay = null;

                try {
                    switch (get()) {
                        case AVAILABLE -> {
                            mapPanel.setSelectedBay(bayId);
                            if (fromPicker) mapPanel.focusSelectedBay();
                            status.setText(bayId + " selected");
                        }
                        case UNAVAILABLE -> status.setText(bayId + " is unavailable.");
                        case NOT_ELIGIBLE -> status.setText(
                                "Your account cannot use " + bayId + ".");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    status.setText("Availability check interrupted.");
                } catch (ExecutionException e) {
                    status.setText("Database error. Could not check this bay.");
                    e.getCause().printStackTrace();
                }
            }
        };
        bayCheck.execute();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(CarParkUI::new);
    }
}
