package ie.tus.carpark;

import java.awt.*;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import javax.swing.*;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

public final class AdminBookingsPanel extends JPanel {
    private final JFrame owner;
    private final String administrator;
    private final Clock clock;
    private final Runnable onAvailabilityChanged;
    private final AdminBookingRepository repository;
    private final BookingConfirmationEmail emails = new BookingConfirmationEmail();
    private final JTextField query = new JTextField(28);
    private final JButton search = new JButton("Search");
    private final JButton showAll = new JButton("Show all");
    private final JButton assign = new JButton("Assign booking");
    private final JButton cancel = new JButton("Cancel selected booking");
    private final JLabel status = new JLabel("Loading bookings...");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[] {"Username", "Email", "Bay", "Date", "Start", "End"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private List<AdminBookingRepository.ManagedBooking> rows = List.of();
    private SwingWorker<List<AdminBookingRepository.ManagedBooking>, Void> lookup;
    private SwingWorker<List<LocalDateTime>, Void> hoursLookup;
    private SwingWorker<ActionResult, Void> action;
    private BookingDialog assignmentDialog;
    private boolean closed;

    public AdminBookingsPanel(JFrame owner, String administrator, Clock clock,
                              Runnable onAvailabilityChanged) {
        super(new BorderLayout(0, 20));
        this.owner = owner;
        this.administrator = administrator;
        this.clock = clock.withZone(BookingRepository.CAMPUS_ZONE);
        this.onAvailabilityChanged = onAvailabilityChanged;
        repository = new AdminBookingRepository(this.clock);

        Color navy = new Color(22, 43, 65);
        Font font = new Font("Segoe UI", Font.PLAIN, 14);
        setBackground(new Color(245, 248, 251));
        setBorder(BorderFactory.createEmptyBorder(26, 26, 24, 26));
        JLabel title = new JLabel("Admin bookings");
        title.setFont(font.deriveFont(Font.BOLD, 25f));
        title.setForeground(navy);
        status.setFont(font);
        status.setForeground(new Color(91, 108, 126));
        JPanel heading = new JPanel(new BorderLayout(0, 8));
        heading.setOpaque(false);
        heading.add(title, BorderLayout.NORTH);
        heading.add(status, BorderLayout.CENTER);
        JPanel searchRow = new JPanel(new BorderLayout(12, 0));
        searchRow.setOpaque(false);
        JLabel searchLabel = new JLabel("Username or email");
        searchLabel.setLabelFor(query);
        searchLabel.setFont(font.deriveFont(Font.BOLD, 13f));
        query.setFont(font);
        query.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(212, 221, 231)),
                BorderFactory.createEmptyBorder(9, 12, 9, 12)));
        searchRow.add(searchLabel, BorderLayout.WEST);
        searchRow.add(query, BorderLayout.CENTER);
        JPanel searchActions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 8, 0));
        searchActions.setOpaque(false);
        searchActions.add(search);
        searchActions.add(showAll);
        searchRow.add(searchActions, BorderLayout.EAST);
        JPanel top = new JPanel(new BorderLayout(0, 22));
        top.setOpaque(false);
        top.add(heading, BorderLayout.NORTH);
        top.add(searchRow, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(44);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setFillsViewportHeight(true);
        table.setFont(font);
        table.setSelectionBackground(new Color(226, 236, 248));
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(
                    JTable source, Object value, boolean selected, boolean focused,
                    int row, int column) {
                super.getTableCellRendererComponent(source, value, selected, focused, row, column);
                setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
                setForeground(navy);
                setBackground(selected ? source.getSelectionBackground()
                        : row % 2 == 0 ? Color.WHITE : new Color(247, 249, 252));
                return this;
            }
        });
        table.getTableHeader().setFont(font.deriveFont(Font.BOLD, 12f));
        table.getTableHeader().setPreferredSize(new Dimension(800, 40));
        table.getTableHeader().setReorderingAllowed(false);
        int[] widths = {145, 230, 130, 120, 75, 75};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(212, 221, 231)));
        scroll.getViewport().setBackground(Color.WHITE);
        add(scroll, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 10, 0));
        actions.setOpaque(false);
        actions.add(assign);
        actions.add(cancel);
        add(actions, BorderLayout.SOUTH);
        for (JButton button : new JButton[] {search, showAll, assign, cancel}) {
            button.setUI(new BasicButtonUI());
            button.setFont(font.deriveFont(Font.BOLD, 13f));
            button.setBackground(Color.WHITE);
            button.setForeground(button == cancel ? new Color(160, 44, 58) : navy);
            button.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(212, 221, 231)),
                    BorderFactory.createEmptyBorder(11, 16, 11, 16)));
            button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        search.addActionListener(event -> refresh());
        query.addActionListener(event -> refresh());
        showAll.addActionListener(event -> { query.setText(""); refresh(); });
        cancel.addActionListener(event -> cancelSelected());
        assign.addActionListener(event -> showAssignment());
        updateButtons();
    }

    public void refresh() {
        if (closed || action != null) return;
        if (lookup != null) lookup.cancel(true);
        String term = query.getText().trim();
        status.setText("Loading bookings...");
        cancel.setEnabled(false);
        lookup = new SwingWorker<>() {
            @Override protected List<AdminBookingRepository.ManagedBooking> doInBackground()
                    throws Exception {
                return repository.search(administrator, term);
            }

            @Override protected void done() {
                if (closed || lookup != this) return;
                lookup = null;
                try {
                    rows = get();
                    model.setRowCount(0);
                    for (var booking : rows) {
                        model.addRow(new Object[] {booking.username(), booking.email(),
                                booking.bayId(), booking.start().toLocalDate(),
                                booking.start().toLocalTime(), booking.start().plusHours(1).toLocalTime()});
                    }
                    status.setText(rows.isEmpty() ? "No matching bookings."
                            : rows.size() + (term.isEmpty() ? " bookings" : " matching bookings"));
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    status.setText("Could not load bookings. " + error.getCause().getMessage());
                }
                updateButtons();
            }
        };
        lookup.execute();
    }

    private void updateButtons() {
        boolean ready = !closed && action == null;
        assign.setEnabled(ready);
        search.setEnabled(ready);
        showAll.setEnabled(ready);
        query.setEnabled(ready);
        table.setEnabled(ready);
        cancel.setEnabled(ready && lookup == null && table.getSelectedRow() >= 0);
    }

    private AdminBookingRepository.ManagedBooking selectedBooking() {
        int selected = table.getSelectedRow();
        return selected < 0 ? null : rows.get(table.convertRowIndexToModel(selected));
    }

    private void cancelSelected() {
        var booking = selectedBooking();
        if (booking == null || !cancel.isEnabled()) return;
        int answer = JOptionPane.showConfirmDialog(owner,
                "Cancel " + booking.bayId() + " for " + booking.username()
                        + " on " + booking.start().toLocalDate() + " at "
                        + booking.start().toLocalTime() + "?",
                "Cancel user booking", JOptionPane.YES_NO_OPTION);
        if (answer == JOptionPane.YES_OPTION) {
            runAction(booking.username(), booking.bayId(), booking.start(), true);
        }
    }

    private void showAssignment() {
        var selected = selectedBooking();
        JTextField username = new JTextField(selected == null ? "" : selected.username(), 24);
        JComboBox<String> bay = new JComboBox<>(
                BookingRepository.mappedBayIds().toArray(String[]::new));
        if (selected != null) bay.setSelectedItem(selected.bayId());
        bay.setMaximumRowCount(12);
        JPanel fields = new JPanel(new GridLayout(0, 2, 12, 12));
        fields.add(new JLabel("Assign to username"));
        fields.add(username);
        fields.add(new JLabel("Parking bay"));
        fields.add(bay);
        if (JOptionPane.showConfirmDialog(owner, fields, "Assign booking",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        String target = username.getText().trim();
        if (target.isEmpty()) {
            JOptionPane.showMessageDialog(owner, "Enter the user's username.");
            return;
        }
        String bayId = (String) bay.getSelectedItem();
        BookingDialog dialog = new BookingDialog(owner, bayId, firstBookableDate(),
                date -> loadHours(target, bayId, date),
                request -> runAction(target, request.bayId(), request.slot(), false));
        assignmentDialog = dialog;
        dialog.setAvailableSlots(List.of());
        loadHours(target, bayId, firstBookableDate());
        Timer rollover = new Timer(1000, event -> dialog.advanceDate(firstBookableDate()));
        rollover.start();
        try {
            dialog.setVisible(true);
        } finally {
            rollover.stop();
            if (hoursLookup != null) {
                hoursLookup.cancel(true);
                hoursLookup = null;
            }
            assignmentDialog = null;
        }
    }

    private LocalDate firstBookableDate() {
        LocalDateTime now = LocalDateTime.now(clock);
        return now.toLocalTime().isBefore(LocalTime.of(BookingRepository.CLOSING_HOUR, 0))
                ? now.toLocalDate() : now.toLocalDate().plusDays(1);
    }

    private void loadHours(String target, String bayId, LocalDate date) {
        if (hoursLookup != null) hoursLookup.cancel(true);
        BookingDialog dialog = assignmentDialog;
        hoursLookup = new SwingWorker<>() {
            @Override protected List<LocalDateTime> doInBackground() throws Exception {
                return repository.availableSlots(administrator, target, bayId, date);
            }

            @Override protected void done() {
                if (closed || hoursLookup != this || assignmentDialog != dialog) return;
                hoursLookup = null;
                try {
                    dialog.setAvailableSlots(get());
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    dialog.showAvailabilityError();
                    status.setText(error.getCause().getMessage());
                }
            }
        };
        hoursLookup.execute();
    }

    private void runAction(String target, String bayId, LocalDateTime slot, boolean cancellation) {
        if (closed || action != null) return;
        if (lookup != null) {
            lookup.cancel(true);
            lookup = null;
        }
        BookingDialog dialog = assignmentDialog;
        if (dialog != null) dialog.setBookingInProgress(true);
        status.setText(cancellation ? "Cancelling booking..." : "Assigning booking...");
        action = new SwingWorker<>() {
            @Override protected ActionResult doInBackground() throws Exception {
                BookingRepository.Booking saved = cancellation
                        ? repository.cancel(administrator, target, bayId, slot)
                        : repository.assign(administrator, target, bayId, slot);
                try {
                    if (cancellation) emails.sendCancellation(saved);
                    else emails.send(saved);
                    return new ActionResult(saved, null);
                } catch (Exception error) {
                    return new ActionResult(saved, Objects.toString(error.getMessage(),
                            "Check the Gmail SMTP configuration."));
                }
            }

            @Override protected void done() {
                if (closed || action != this) return;
                action = null;
                updateButtons();
                try {
                    ActionResult result = get();
                    if (dialog != null) dialog.dispose();
                    onAvailabilityChanged.run();
                    refresh();
                    String message = (cancellation ? "Cancelled " : "Assigned ") + bayId
                            + " for " + target + " on " + slot.toLocalDate()
                            + " at " + slot.toLocalTime() + ".";
                    message += result.emailError() == null
                            ? "\nConfirmation email sent to " + result.booking().email() + "."
                            : "\nThe change is saved, but the email could not be sent."
                                    + "\n" + result.emailError();
                    JOptionPane.showMessageDialog(owner, message,
                            cancellation ? "Booking cancelled" : "Booking assigned",
                            result.emailError() == null ? JOptionPane.INFORMATION_MESSAGE
                                    : JOptionPane.WARNING_MESSAGE);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    if (dialog != null) dialog.setBookingInProgress(false);
                } catch (ExecutionException error) {
                    if (dialog != null) {
                        dialog.setBookingInProgress(false);
                        loadHours(target, bayId, slot.toLocalDate());
                    }
                    refresh();
                    JOptionPane.showMessageDialog(owner, error.getCause().getMessage(),
                            "Could not update booking", JOptionPane.WARNING_MESSAGE);
                }
            }
        };
        action.execute();
        updateButtons();
    }

    public void close() {
        closed = true;
        if (lookup != null) lookup.cancel(true);
        if (hoursLookup != null) hoursLookup.cancel(true);
        if (assignmentDialog != null) assignmentDialog.dispose();
    }

    private record ActionResult(BookingRepository.Booking booking, String emailError) {}
}
