package ie.tus.carpark;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.Objects;
import java.util.Map;
import java.util.HashMap;
import java.util.function.Consumer;
import javax.swing.*;

public final class ParkingMapPanel extends JPanel {
    private final Image map;
    private final List<Bay> bays = loadBays();
    private final Consumer<Point> onMapClick;
    private final Timer animation = new Timer(16, e -> animate());
    private Consumer<String> onBayHover = id -> {};
    private Consumer<String> onBayClick = id -> {};
    private Bay hovered;
    private Bay selected;
    private Map<String, Color> occupancyColors = Map.of();
    private List<Bay> nearby = List.of();
    private Point2D.Double destination;
    private double zoom = 0.25;
    private double target = zoom;
    private double x;
    private double y;
    private double startX;
    private double startY;
    private Point press;
    private Point pointer;
    private Point anchor;
    private boolean dragging;

    public ParkingMapPanel(Image map, Consumer<Point> onMapClick) {
        this.map = Objects.requireNonNull(map);
        this.onMapClick = Objects.requireNonNull(onMapClick);
        setBackground(new Color(238, 242, 246));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        MouseAdapter input = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                pointer = e.getPoint();
                updateHover();
            }

            @Override public void mouseExited(MouseEvent e) {
                pointer = null;
                updateHover();
            }

            @Override public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e)) return;
                animation.stop();
                destination = null;
                target = zoom;
                press = e.getPoint();
                startX = x;
                startY = y;
                repaint();
            }

            @Override public void mouseDragged(MouseEvent e) {
                if (press == null || (!dragging && press.distance(e.getPoint()) < 4)) return;
                dragging = true;
                setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
                x = startX + e.getX() - press.x;
                y = startY + e.getY() - press.y;
                updateHover();
                repaint();
            }

            @Override public void mouseReleased(MouseEvent e) {
                if (press == null || !SwingUtilities.isLeftMouseButton(e)) return;
                boolean click = !dragging && press.distance(e.getPoint()) < 4;
                press = null;
                dragging = false;
                pointer = contains(e.getPoint()) ? e.getPoint() : null;
                setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                updateHover();
                repaint();

                if (click && pointer != null) {
                    double imageX = (pointer.x - x) / zoom;
                    double imageY = (pointer.y - y) / zoom;
                    Bay bay = hovered;
                    onBayClick.accept(bay == null ? null : bay.id);
                    if (imageX >= 0 && imageY >= 0
                            && imageX < map.getWidth(ParkingMapPanel.this)
                            && imageY < map.getHeight(ParkingMapPanel.this)) {
                        onMapClick.accept(new Point((int) imageX, (int) imageY));
                    }
                }
            }

            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                if (press != null) return;
                if (destination != null) {
                    destination = null;
                    target = zoom;
                }
                anchor = e.getPoint();
                pointer = anchor;
                target = Math.max(Math.min(0.1, zoom), Math.min(3, target
                        * Math.pow(1.15, -e.getPreciseWheelRotation())));
                if (target != zoom && !animation.isRunning()) animation.start();
            }
        };
        addMouseListener(input);
        addMouseMotionListener(input);
        addMouseWheelListener(input);
    }

    public void setBayHoverListener(Consumer<String> listener) {
        onBayHover = Objects.requireNonNull(listener);
    }

    public void setBayClickListener(Consumer<String> listener) {
        onBayClick = Objects.requireNonNull(listener);
    }

    public void clearBayOccupancy() {
        occupancyColors = Map.of();
        repaint();
    }

    public void setBayOccupancy(Map<String, Integer> bookedSlots, int totalSlots) {
        Objects.requireNonNull(bookedSlots, "bookedSlots");
        ParkingSchedule.occupancyColor(0, totalSlots);
        Map<String, Color> colors = new HashMap<>();
        for (Bay bay : bays) {
            int booked = bookedSlots.getOrDefault(bay.id, 0);
            colors.put(bay.id, ParkingSchedule.occupancyColor(booked, totalSlots));
        }
        occupancyColors = Map.copyOf(colors);
        repaint();
    }

    public String getSelectedBayId() {
        return selected == null ? null : selected.id;
    }

    public void setSelectedBay(String bayId) {
        if (bayId == null) {
            selected = null;
            repaint();
            return;
        }

        for (Bay bay : bays) {
            if (bay.id.equals(bayId)) {
                selected = bay;
                repaint();
                return;
            }
        }
        throw new IllegalArgumentException("Unknown parking bay: " + bayId);
    }

    private List<Bay> nearestBays(double imageX, double imageY) {
        return bays.stream()
                .sorted(Comparator.comparingDouble(bay -> {
                    Rectangle2D bounds = bay.shape.getBounds2D();
                    return Point2D.distanceSq(imageX, imageY,
                            bounds.getCenterX(), bounds.getCenterY());
                }))
                .limit(12)
                .toList();
    }

    List<String> nearestBayIds(double imageX, double imageY) {
        return nearestBays(imageX, imageY).stream().map(bay -> bay.id).toList();
    }

    void focusSelectedBay() {
        if (selected == null) return;
        nearby = List.of();
        focus(selected.shape.getBounds2D(), 3.0, 36);
    }

    public void focusNear(double imageX, double imageY) {
        nearby = nearestBays(imageX, imageY);
        if (nearby.isEmpty()) {
            showCampus();
            return;
        }

        Rectangle2D bounds = nearby.get(0).shape.getBounds2D();
        for (Bay bay : nearby) bounds.add(bay.shape.getBounds2D());
        focus(bounds, 1.8, 48);
    }

    public void showCampus() {
        nearby = List.of();
        focus(new Rectangle2D.Double(0, 0, map.getWidth(this), map.getHeight(this)),
                1.0, 16);
    }

    private void focus(Rectangle2D bounds, double maxZoom, int padding) {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        target = Math.min(maxZoom, Math.min(
                getWidth() / (bounds.getWidth() + padding * 2),
                getHeight() / (bounds.getHeight() + padding * 2)));
        destination = new Point2D.Double(
                getWidth() / 2.0 - bounds.getCenterX() * target,
                getHeight() / 2.0 - bounds.getCenterY() * target);
        animation.start();
    }

    private void animate() {
        if (destination != null) {
            zoom += (target - zoom) * 0.25;
            x += (destination.x - x) * 0.25;
            y += (destination.y - y) * 0.25;
            if (Math.abs(zoom - target) < 0.001 && destination.distance(x, y) < 0.5) {
                zoom = target;
                x = destination.x;
                y = destination.y;
                destination = null;
                animation.stop();
            }
            updateHover();
            repaint();
            return;
        }
        double next = zoom + (target - zoom) * 0.25;
        if (Math.abs(target - next) < 0.001) {
            next = target;
            animation.stop();
        }
        double ratio = next / zoom;
        x = anchor.x - (anchor.x - x) * ratio;
        y = anchor.y - (anchor.y - y) * ratio;
        zoom = next;
        updateHover();
        repaint();
    }

    private void updateHover() {
        Bay next = null;
        if (pointer != null && !dragging) {
            double imageX = (pointer.x - x) / zoom;
            double imageY = (pointer.y - y) / zoom;
            for (Bay bay : bays) {
                if (bay.shape.contains(imageX, imageY)) {
                    next = bay;
                    break;
                }
            }
        }
        if (next != hovered) {
            hovered = next;
            repaint();
            onBayHover.accept(next == null ? null : next.id);
        }
    }

    @Override public void removeNotify() {
        animation.stop();
        target = zoom;
        destination = null;
        super.removeNotify();
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D canvas = (Graphics2D) g.create();
        try {
            canvas.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    dragging || animation.isRunning()
                        ? RenderingHints.VALUE_INTERPOLATION_BILINEAR
                        : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            canvas.translate(x, y);
            canvas.scale(zoom, zoom);
            canvas.drawImage(map, 0, 0, this);
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setStroke(new BasicStroke((float) (1.0 / zoom)));
            for (Bay bay : bays) {
                Color color = occupancyColors.get(bay.id);
                if (color != null) {
                    canvas.setColor(color);
                    canvas.fill(bay.shape);
                }
            }
            for (Bay bay : nearby) {
                canvas.setColor(new Color(255, 209, 61, 92));
                if (occupancyColors.isEmpty()) canvas.fill(bay.shape);
                canvas.setColor(new Color(116, 78, 10));
                canvas.draw(bay.shape);
            }
            if (selected != null) {
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.setColor(new Color(22, 210, 93, 185));
                if (occupancyColors.isEmpty()) canvas.fill(selected.shape);
                canvas.setStroke(new BasicStroke((float) (2.0 / zoom)));
                canvas.setColor(new Color(0, 65, 110));
                canvas.draw(selected.shape);
            }
            if (hovered != null && hovered != selected) {
                canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                canvas.setColor(new Color(35, 102, 255, 120));
                canvas.fill(hovered.shape);
                canvas.setStroke(new BasicStroke((float) (1.5 / zoom)));
                canvas.setColor(new Color(17, 48, 110));
                canvas.draw(hovered.shape);
            }
        } finally {
            canvas.dispose();
        }
    }

    private static List<Bay> loadBays() {
        InputStream stream = ParkingMapPanel.class.getResourceAsStream("/parking-bays.csv");
        if (stream == null) throw new IllegalStateException("Missing /parking-bays.csv");
        List<Bay> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String row;
            while ((row = reader.readLine()) != null) {
                String[] values = row.split(",");
                Path2D.Double shape = new Path2D.Double();
                shape.moveTo(Double.parseDouble(values[1]), Double.parseDouble(values[2]));
                for (int i = 3; i < values.length; i += 2) {
                    shape.lineTo(Double.parseDouble(values[i]), Double.parseDouble(values[i + 1]));
                }
                shape.closePath();
                result.add(new Bay(values[0], shape));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read parking bay outlines", e);
        }
        return result;
    }

    private static final class Bay {
        final String id;
        final Shape shape;

        Bay(String id, Shape shape) {
            this.id = id;
            this.shape = shape;
        }
    }
}
