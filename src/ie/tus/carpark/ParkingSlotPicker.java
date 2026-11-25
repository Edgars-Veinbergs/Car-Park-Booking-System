package ie.tus.carpark;

import java.awt.FlowLayout;
import java.awt.Component;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;

public final class ParkingSlotPicker extends JPanel {
    private static final String PLACEHOLDER = "Choose an hourly slot";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final JComboBox<Object> slots = new JComboBox<>();
    private final Consumer<LocalDateTime> onSelection;
    private boolean updating;

    public ParkingSlotPicker(Consumer<LocalDateTime> onSelection) {
        super(new FlowLayout(FlowLayout.LEADING));
        this.onSelection = Objects.requireNonNull(onSelection, "onSelection");
        JLabel label = new JLabel("Time slot");
        label.setLabelFor(slots);
        add(label);
        add(slots);
        slots.addItem(PLACEHOLDER);
        slots.setEnabled(false);
        slots.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                Object display = value;
                if (value instanceof LocalDateTime start) {
                    display = TIME.format(start) + " - " + TIME.format(start.plusHours(1));
                }
                return super.getListCellRendererComponent(
                        list, display, index, selected, focused);
            }
        });
        slots.addActionListener(event -> {
            if (!updating) {
                Object selected = slots.getSelectedItem();
                this.onSelection.accept(
                        selected instanceof LocalDateTime start ? start : null);
            }
        });
    }

    public void setAvailableSlots(List<LocalDateTime> available) {
        List<LocalDateTime> snapshot = List.copyOf(available);
        boolean hadSelection = slots.getSelectedItem() instanceof LocalDateTime;
        updating = true;
        try {
            slots.removeAllItems();
            slots.addItem(PLACEHOLDER);
            for (LocalDateTime slot : snapshot) {
                slots.addItem(slot);
            }
            slots.setSelectedIndex(0);
            slots.setEnabled(!snapshot.isEmpty());
        } finally {
            updating = false;
        }
        if (hadSelection) {
            onSelection.accept(null);
        }
    }
}
