package ie.tus.carpark;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.time.format.DateTimeFormatter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.plaf.basic.BasicButtonUI;
import java.time.LocalDate;
import java.time.Clock;
import java.time.LocalTime;
import javax.swing.table.DefaultTableModel;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import javax.swing.*;

public class CarParkUI extends JFrame {
    private final ParkingMapPanel mapPanel;
    private final JTabbedPane tabs = new JTabbedPane();
    private AdminBookingsPanel adminPanel;
    private SwingWorker<Boolean, Void> adminAccessCheck;
    private final JLabel status = new JLabel("Log in to select a bay.");
    private final JButton findParking = new JButton("Find parking");

    private final JButton refreshButton = new JButton("Refresh availability");
    private final JSpinner bookingDate = new JSpinner(new SpinnerDateModel());
    private final Clock clock;
    private final BookingRepository bookings;
    private final Timer dateTimer = new Timer(1000, event -> advanceBookingDate());
    private final JButton refreshBookings = new JButton("Refresh bookings");
    private final JLabel bookingsStatus = new JLabel("Log in to see your bookings.");
    private final DefaultTableModel bookingsModel = new DefaultTableModel(
            new String[] {"Bay", "Date", "Start", "End", "Email"}, 0) {
        @Override public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable bookingsTable = new JTable(bookingsModel);
    private final JButton cancelBooking = new JButton("Cancel selected booking");
    private SwingWorker<BookingOutcome, Void> cancellationTask;
    private SwingWorker<List<BookingRepository.Booking>, Void> bookingsCheck;
    private BookingDialog bookingDialog;
    private SwingWorker<List<LocalDateTime>, Void> hoursCheck;
    private String username;
    private String pendingBay;

    private SwingWorker<BayHours, Void> bayCheck;
    private SwingWorker<Map<String, Integer>, Void> dayCheck;
    private final BookingConfirmationEmail confirmationEmail = new BookingConfirmationEmail();
    private SwingWorker<BookingOutcome, Void> bookingTask;

    public CarParkUI() {
        this(Clock.system(BookingRepository.CAMPUS_ZONE));
    }

    public CarParkUI(Clock clock) {
        super("Car Park UI");
        this.clock = Objects.requireNonNull(clock).withZone(BookingRepository.CAMPUS_ZONE);
        bookings = new BookingRepository(this.clock);
        setBookingDate(firstBookableDate());
        setSize(900, 650);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        ImageIcon map = new ImageIcon(Objects.requireNonNull(
                CarParkUI.class.getResource("/Map.png"), "Missing Map.png"));
        mapPanel = new ParkingMapPanel(map.getImage(), point -> {});
        mapPanel.setBayClickListener(this::checkBaySelection);
        JPanel parking = new JPanel(new BorderLayout());
        parking.add(createBuildingFilter(), BorderLayout.NORTH);
        parking.add(mapPanel, BorderLayout.CENTER);
        parking.add(createBookingControls(), BorderLayout.SOUTH);

        tabs.addTab("Find parking", parking);
        tabs.addTab("My bookings", createMyBookingsTab());
        tabs.addChangeListener(event -> {
            if (tabs.getSelectedIndex() == 1) refreshMyBookings();
            if (adminPanel != null && tabs.getSelectedComponent() == adminPanel) adminPanel.refresh();
        });
        add(tabs, BorderLayout.CENTER);
        dateTimer.start();
        setVisible(true);
        new Account(this::onLoginSuccess);
    }

    private LocalDate firstBookableDate() {
        LocalDateTime now = LocalDateTime.now(clock);
        return now.toLocalTime().isBefore(LocalTime.of(BookingRepository.CLOSING_HOUR, 0))
                ? now.toLocalDate() : now.toLocalDate().plusDays(1);
    }

    private void setBookingDate(LocalDate date) {
        bookingDate.setValue(Date.from(date.atTime(12, 0)
                .atZone(BookingRepository.CAMPUS_ZONE).toInstant()));
    }

    private void advanceBookingDate() {
        LocalDate first = firstBookableDate();
        if (bookingDialog != null) bookingDialog.advanceDate(first);
        if (bookingTask == null && selectedDate().isBefore(first)) {
            setBookingDate(first);
        }
    }

    private JPanel createMyBookingsTab() {
        Color navy = new Color(22, 43, 65);
        Color muted = new Color(91, 108, 126);
        Color outline = new Color(212, 221, 231);
        Font bodyFont = new Font("Segoe UI", Font.PLAIN, 14);
        JTable table = bookingsTable;
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(event -> updateCancelButton());
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.setFont(bodyFont);
        table.setRowHeight(46);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setBackground(Color.WHITE);
        table.setSelectionBackground(new Color(226, 236, 248));
        table.setSelectionForeground(navy);
        table.setPreferredScrollableViewportSize(new Dimension(740, 280));
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(
                    JTable source, Object value, boolean selected, boolean focused,
                    int row, int column) {
                super.getTableCellRendererComponent(source, value, selected, focused, row, column);
                setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
                setForeground(navy);
                setBackground(selected ? source.getSelectionBackground()
                        : row % 2 == 0 ? Color.WHITE : new Color(247, 249, 252));
                if (value instanceof LocalDate day) {
                    setText(day.format(DateTimeFormatter.ofPattern("dd MMM yyyy", java.util.Locale.ENGLISH)));
                } else if (value instanceof LocalTime time) {
                    setText(time.format(DateTimeFormatter.ofPattern("HH:mm")));
                } else if (value == null) {
                    setText("");
                }
                return this;
            }
        });
        int[] widths = {150, 150, 90, 90, 260};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.getTableHeader().setPreferredSize(new Dimension(740, 42));
        table.getTableHeader().setReorderingAllowed(false);
        TableCellRenderer originalHeader = table.getTableHeader().getDefaultRenderer();
        table.getTableHeader().setDefaultRenderer((source, value, selected, focused, row, column) -> {
            Component rendered = originalHeader.getTableCellRendererComponent(
                    source, value, selected, focused, row, column);
            rendered.setFont(bodyFont.deriveFont(Font.BOLD, 12f));
            rendered.setForeground(navy);
            rendered.setBackground(new Color(239, 244, 250));
            if (rendered instanceof JLabel label) {
                label.setOpaque(true);
                label.setHorizontalAlignment(SwingConstants.LEADING);
                label.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, outline),
                        BorderFactory.createEmptyBorder(0, 14, 0, 14)));
            }
            return rendered;
        });

        cancelBooking.setEnabled(false);
        cancelBooking.addActionListener(event -> cancelSelectedBooking());
        styleBookingsButton(cancelBooking, true);
        refreshBookings.setEnabled(false);
        refreshBookings.addActionListener(event -> refreshMyBookings());
        styleBookingsButton(refreshBookings, false);

        JLabel title = new JLabel("My bookings");
        title.setFont(bodyFont.deriveFont(Font.BOLD, 25f));
        title.setForeground(navy);
        bookingsStatus.setFont(bodyFont);
        bookingsStatus.setForeground(muted);
        JPanel headingText = new JPanel(new BorderLayout(0, 8));
        headingText.setOpaque(false);
        headingText.add(title, BorderLayout.NORTH);
        headingText.add(bookingsStatus, BorderLayout.SOUTH);
        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setOpaque(false);
        header.add(headingText, BorderLayout.CENTER);
        JPanel refreshAction = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 4));
        refreshAction.setOpaque(false);
        refreshAction.add(refreshBookings);
        header.add(refreshAction, BorderLayout.EAST);

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(outline));
        scroll.getViewport().setBackground(Color.WHITE);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        actions.setOpaque(false);
        actions.add(cancelBooking);
        JPanel panel = new JPanel(new BorderLayout(0, 22));
        panel.setBackground(new Color(245, 248, 251));
        panel.setBorder(BorderFactory.createEmptyBorder(26, 26, 24, 26));
        panel.add(header, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        panel.add(actions, BorderLayout.SOUTH);
        updateCancelButton();
        return panel;
    }

    private static void styleBookingsButton(JButton button, boolean cancellation) {
        button.setUI(new BasicButtonUI());
        button.setFont(new Font("Segoe UI", Font.BOLD, 13));
        button.setBackground(Color.WHITE);
        button.setForeground(cancellation ? new Color(160, 44, 58) : new Color(22, 43, 65));
        button.setOpaque(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(cancellation
                        ? new Color(224, 181, 187) : new Color(212, 221, 231)),
                BorderFactory.createEmptyBorder(12, 18, 12, 18)));
    }
    private void refreshMyBookings() {
        if (username == null || cancellationTask != null) return;
        if (bookingsCheck != null) bookingsCheck.cancel(true);
        String account = username;
        cancelBooking.setEnabled(false);
        bookingsStatus.setText("Loading your bookings...");
        bookingsCheck = new SwingWorker<>() {
            @Override protected List<BookingRepository.Booking> doInBackground() throws Exception {
                return bookings.findByUsername(account);
            }

            @Override protected void done() {
                if (bookingsCheck != this) return;
                bookingsCheck = null;
                try {
                    List<BookingRepository.Booking> rows = get();
                    bookingsModel.setRowCount(0);
                    for (BookingRepository.Booking booking : rows) {
                        bookingsModel.addRow(new Object[] {booking.bayId(),
                                booking.start().toLocalDate(), booking.start().toLocalTime(),
                                booking.end().toLocalTime(), booking.email()});
                    }
                    bookingsStatus.setText(rows.isEmpty()
                            ? "You have no bookings." : rows.size() + " booking(s)");
                    updateCancelButton();
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    bookingsStatus.setText("Could not load your bookings. Try Refresh bookings.");
                    error.getCause().printStackTrace();
                }
            }
        };
        bookingsCheck.execute();
    }

    private void updateCancelButton() {
        cancelBooking.setEnabled(username != null && bookingsTable.getSelectedRow() >= 0
                && bookingsCheck == null && cancellationTask == null);
        cancelBooking.setBackground(cancelBooking.isEnabled()
                ? new Color(255, 247, 248) : new Color(236, 240, 245));
    }

    private void cancelSelectedBooking() {
        if (!cancelBooking.isEnabled()) return;
        int row = bookingsTable.convertRowIndexToModel(bookingsTable.getSelectedRow());
        String bayId = (String) bookingsModel.getValueAt(row, 0);
        LocalDate day = (LocalDate) bookingsModel.getValueAt(row, 1);
        LocalTime start = (LocalTime) bookingsModel.getValueAt(row, 2);
        int answer = JOptionPane.showConfirmDialog(this,
                "Cancel " + bayId + " on " + day + " at " + start + "?",
                "Cancel booking", JOptionPane.YES_NO_OPTION);
        if (answer != JOptionPane.YES_OPTION) return;
        String account = username;
        cancelBooking.setEnabled(false);
        refreshBookings.setEnabled(false);
        bookingsTable.setEnabled(false);
        bookingsStatus.setText("Cancelling your booking...");
        cancellationTask = new SwingWorker<>() {
            @Override protected BookingOutcome doInBackground() throws Exception {
                BookingRepository.Booking cancelled = bookings.cancel(
                        account, bayId, day.atTime(start));
                try {
                    confirmationEmail.sendCancellation(cancelled);
                    return new BookingOutcome(cancelled, null);
                } catch (Exception deliveryError) {
                    return new BookingOutcome(cancelled, Objects.toString(deliveryError.getMessage(),
                            "Check the Gmail SMTP configuration."));
                }
            }

            @Override protected void done() {
                cancellationTask = null;
                if (!isDisplayable()) return;
                bookingsTable.setEnabled(true);
                refreshBookings.setEnabled(true);
                try {
                    BookingOutcome outcome = get();
                    String message = "Cancelled " + bayId + " on " + day + " at " + start + ".";
                    if (outcome.emailError() == null) {
                        message += "\nCancellation email sent to " + outcome.booking().email() + ".";
                    } else {
                        message += "\nYour booking is cancelled, but the email could not be sent."
                                + "\n" + outcome.emailError();
                    }
                    refreshMyBookings();
                    refreshOccupancy();
                    JOptionPane.showMessageDialog(CarParkUI.this, message,
                            "Booking cancelled", outcome.emailError() == null
                                    ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    bookingsStatus.setText("Cancellation interrupted. Refresh your bookings.");
                    updateCancelButton();
                } catch (ExecutionException error) {
                    refreshMyBookings();
                    JOptionPane.showMessageDialog(CarParkUI.this, error.getCause().getMessage(),
                            "Could not cancel booking", JOptionPane.WARNING_MESSAGE);
                }
            }
        };
        cancellationTask.execute();
    }

    private JPanel createBookingControls() {
        JSpinner.DateEditor editor = new JSpinner.DateEditor(bookingDate, "yyyy-MM-dd");
        editor.getFormat().setTimeZone(java.util.TimeZone.getTimeZone(BookingRepository.CAMPUS_ZONE));
        editor.getFormat().setLenient(false);
        bookingDate.setEditor(editor);
        JPanel dateRow = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JLabel dateLabel = new JLabel("Booking date");
        dateLabel.setLabelFor(bookingDate);
        dateRow.add(dateLabel);
        dateRow.add(bookingDate);
        dateRow.add(new JLabel("Hourly parking 08:00 - 18:00"));
        refreshButton.setEnabled(false);
        refreshButton.addActionListener(event -> refreshAvailability());
        dateRow.add(refreshButton);

        bookingDate.addChangeListener(event -> {
            clearBaySelection();
            refreshOccupancy();
            status.setText(username == null ? "Log in to select a bay."
                    : "Choose a bay for " + selectedDate() + ".");
        });
        JPanel legend = new JPanel(new FlowLayout(FlowLayout.LEADING));
        legend.add(new JLabel("Daily bookings"));
        legend.add(new JLabel("Green: none   Yellow: some   Orange: 80%+   Red: full / closed"));
        JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.add(dateRow);

        controls.add(legend);
        controls.add(status);
        return controls;
    }

    private LocalDate selectedDate() {
        return ((Date) bookingDate.getValue()).toInstant()
                .atZone(BookingRepository.CAMPUS_ZONE).toLocalDate();
    }

    private void clearBaySelection() {
        if (bayCheck != null) {
            bayCheck.cancel(true);
            bayCheck = null;
        }
        pendingBay = null;



        mapPanel.setSelectedBay(null);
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
        }, account, selectedDate(), bayId -> selectBay(bayId, true)).setVisible(true);
    }

    private record Building(String name, int mapX, int mapY) {
        @Override public String toString() {
            return name;
        }
    }


    private void onLoginSuccess(String authenticatedUsername) {
        username = authenticatedUsername;
        loadAdminAccess();
        refreshBookings.setEnabled(true);
        advanceBookingDate();
        refreshMyBookings();
        findParking.setEnabled(true);
        refreshButton.setEnabled(true);
        refreshOccupancy();
        status.setText("Choose a bay to open its booking form.");
    }

    private void loadAdminAccess() {
        if (adminAccessCheck != null) adminAccessCheck.cancel(true);
        String account = username;
        adminAccessCheck = new SwingWorker<>() {
            @Override protected Boolean doInBackground() throws Exception {
                return new AdminBookingRepository(clock).isAdmin(account);
            }

            @Override protected void done() {
                if (adminAccessCheck != this) return;
                adminAccessCheck = null;
                try {
                    if (get()) {
                        if (adminPanel != null) {
                            adminPanel.close();
                            tabs.remove(adminPanel);
                        }
                        adminPanel = new AdminBookingsPanel(CarParkUI.this, account, clock, () -> {
                            refreshOccupancy();
                            refreshMyBookings();
                        });
                        tabs.addTab("Admin bookings", adminPanel);
                        tabs.setSelectedComponent(adminPanel);
                    }
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    status.setText("Could not check administrator access.");
                    error.getCause().printStackTrace();
                }
            }
        };
        adminAccessCheck.execute();
    }

    private void refreshAvailability() {
        if (username == null || bookingTask != null) return;
        String bayId = mapPanel.getSelectedBayId();
        refreshOccupancy();
        if (bayId != null) selectBay(bayId, true);
    }

    private void refreshOccupancy() {
        if (dayCheck != null) {
            dayCheck.cancel(true);
            dayCheck = null;
        }
        mapPanel.clearBayOccupancy();
        if (username == null) return;
        LocalDate date = selectedDate();
        dayCheck = new SwingWorker<>() {
            @Override protected Map<String, Integer> doInBackground() throws Exception {
                return bookings.occupancy(date);
            }

            @Override protected void done() {
                if (dayCheck != this) return;
                dayCheck = null;
                try {
                    mapPanel.setBayOccupancy(get(), BookingRepository.DAILY_SLOTS);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    reportDatabaseError(error.getCause());
                }
            }
        };
        dayCheck.execute();
    }

    private void checkBaySelection(String bayId) {
        selectBay(bayId, false);
    }

    private void selectBay(String bayId, boolean fromPicker) {
        if (bookingTask != null) return;
        boolean deselect = bayId == null || !fromPicker && (bayId.equals(pendingBay)
                || bayId.equals(mapPanel.getSelectedBayId()));
        clearBaySelection();
        if (username == null) {
            status.setText("Log in to select a bay.");
            return;
        }
        if (deselect) {
            status.setText("Choose a bay to see its available hours.");
            return;
        }

        String account = username;
        LocalDate date = selectedDate();
        if (date.isBefore(LocalDate.now(clock))) {
            status.setText("Choose today or a future date.");
            return;
        }
        pendingBay = bayId;
        status.setText("Checking " + bayId + "...");
        bayCheck = new SwingWorker<>() {
            @Override protected BayHours doInBackground() throws Exception {
                ParkingRepository.Access access = ParkingRepository.checkAccess(account, bayId);
                List<LocalDateTime> hours = access == ParkingRepository.Access.AVAILABLE
                        ? bookings.availableSlots(account, bayId, date) : List.of();
                return new BayHours(access, hours);
            }

            @Override protected void done() {
                if (bayCheck != this) return;
                bayCheck = null;
                pendingBay = null;
                try {
                    BayHours result = get();
                    if (result.access() == ParkingRepository.Access.NOT_ELIGIBLE) {
                        status.setText("Your account cannot use " + bayId + ".");
                    } else if (result.access() == ParkingRepository.Access.UNAVAILABLE) {
                        status.setText(bayId + " is closed.");
                    } else if (result.hours().isEmpty()) {
                        status.setText("No available hours for " + bayId + " on " + date + ".");
                    } else {
                        mapPanel.setSelectedBay(bayId);
                        if (fromPicker) mapPanel.focusSelectedBay();
                        status.setText(bayId + ": choose an hourly slot for " + date + ".");
                        openBookingDialog(bayId, date, result.hours());
                    }
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    reportDatabaseError(error.getCause());
                }
            }
        };
        bayCheck.execute();
    }

    private void openBookingDialog(String bayId, LocalDate date, List<LocalDateTime> hours) {
        BookingDialog dialog = new BookingDialog(this, bayId, date,
                changedDate -> loadDialogHours(bayId, changedDate), this::bookSelectedHour);
        bookingDialog = dialog;
        dialog.setAvailableSlots(hours);
        dialog.setVisible(true);
        if (hoursCheck != null) {
            hoursCheck.cancel(true);
            hoursCheck = null;
        }
        if (bookingDialog == dialog) bookingDialog = null;
    }

    private void loadDialogHours(String bayId, LocalDate date) {
        if (hoursCheck != null) hoursCheck.cancel(true);
        BookingDialog dialog = bookingDialog;
        String account = username;
        hoursCheck = new SwingWorker<>() {
            @Override protected List<LocalDateTime> doInBackground() throws Exception {
                return bookings.availableSlots(account, bayId, date);
            }

            @Override protected void done() {
                if (hoursCheck != this || bookingDialog != dialog) return;
                hoursCheck = null;
                try {
                    dialog.setAvailableSlots(get());
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException error) {
                    dialog.showAvailabilityError();
                    error.getCause().printStackTrace();
                }
            }
        };
        hoursCheck.execute();
    }

    private void bookSelectedHour(BookingDialog.Request request) {
        if (username == null || bookingTask != null) return;
        String account = username;
        BookingDialog dialog = bookingDialog;
        dialog.setBookingInProgress(true);
        bookingDate.setEnabled(false);
        findParking.setEnabled(false);
        refreshButton.setEnabled(false);
        status.setText("Booking " + request.bayId() + "...");
        bookingTask = new SwingWorker<>() {
            @Override protected BookingOutcome doInBackground() throws Exception {
                BookingRepository.Booking saved = bookings.book(
                        account, request.bayId(), request.slot());
                // The reservation is committed before Gmail is contacted.
                try {
                    confirmationEmail.send(saved);
                    return new BookingOutcome(saved, null);
                } catch (Exception deliveryError) {
                    return new BookingOutcome(saved, Objects.toString(deliveryError.getMessage(),
                            "Check the Gmail SMTP configuration."));
                }
            }

            @Override protected void done() {
                bookingTask = null;
                bookingDate.setEnabled(true);
                findParking.setEnabled(true);
                refreshButton.setEnabled(true);
                try {
                    BookingOutcome outcome = get();
                    dialog.dispose();
                    setBookingDate(request.slot().toLocalDate());
                    advanceBookingDate();
                    clearBaySelection();
                    refreshOccupancy();
                    refreshMyBookings();
                    String message = "Booked " + request.bayId() + " on " + request.slot().toLocalDate()
                            + " from " + request.slot().toLocalTime() + " to "
                            + request.slot().plusHours(1).toLocalTime() + ".";
                    if (outcome.emailError() == null) {
                        message += "\nConfirmation email sent to " + outcome.booking().email() + ".";
                    } else {
                        message += "\nYour booking is saved, but the confirmation email could not be sent."
                                + "\n" + outcome.emailError();
                    }
                    status.setText(outcome.emailError() == null
                            ? "Booking saved. Confirmation email sent."
                            : "Booking saved. Confirmation email failed.");
                    JOptionPane.showMessageDialog(CarParkUI.this, message,
                            "Booking confirmed", outcome.emailError() == null
                                    ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    dialog.setBookingInProgress(false);
                    status.setText("Booking interrupted. Refresh before trying again.");
                } catch (ExecutionException error) {
                    dialog.setBookingInProgress(false);
                    loadDialogHours(request.bayId(), request.slot().toLocalDate());
                    refreshOccupancy();
                    status.setText("Booking failed. Available hours have been refreshed.");
                    JOptionPane.showMessageDialog(dialog, error.getCause().getMessage(),
                            "Could not book", JOptionPane.WARNING_MESSAGE);
                }
            }
        };
        bookingTask.execute();
    }
    private void reportDatabaseError(Throwable error) {
        status.setText("Could not load parking data. Check MySQL and sql/hourly-bookings.sql.");
        error.printStackTrace();
    }

    @Override public void dispose() {
        dateTimer.stop();
        if (adminAccessCheck != null) {
            adminAccessCheck.cancel(true);
            adminAccessCheck = null;
        }
        if (adminPanel != null) adminPanel.close();
        if (hoursCheck != null) {
            hoursCheck.cancel(true);
            hoursCheck = null;
        }
        if (bookingDialog != null) bookingDialog.dispose();
        if (bookingsCheck != null) {
            bookingsCheck.cancel(true);
            bookingsCheck = null;
        }
        if (bayCheck != null) {
            bayCheck.cancel(true);
            bayCheck = null;
        }
        if (dayCheck != null) {
            dayCheck.cancel(true);
            dayCheck = null;
        }
        // A submitted reservation finishes its transaction even if its window closes.
        super.dispose();
    }

    private record BookingOutcome(BookingRepository.Booking booking, String emailError) {}

    private record BayHours(ParkingRepository.Access access, List<LocalDateTime> hours) {}

    public static void main(String[] args) {
        SwingUtilities.invokeLater(CarParkUI::new);
    }
}
