package ie.tus.carpark;

import java.awt.Color;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class ParkingSchedule {
    private ParkingSchedule() {}

    public static List<LocalDateTime> availableSlots(
            LocalDateTime opening, LocalDateTime closing,
            Set<LocalDateTime> booked, LocalDateTime now) {
        validateHours(opening, closing);
        Objects.requireNonNull(booked, "booked");
        Objects.requireNonNull(now, "now");

        List<LocalDateTime> available = new ArrayList<>();
        for (LocalDateTime slot = opening; !slot.plusHours(1).isAfter(closing);
                slot = slot.plusHours(1)) {
            if (!slot.isBefore(now) && !booked.contains(slot)) {
                available.add(slot);
            }
        }
        return List.copyOf(available);
    }

    public static void validateSlot(
            LocalDateTime opening, LocalDateTime closing, LocalDateTime slot,
            Set<LocalDateTime> booked, LocalDateTime now) {
        if (!availableSlots(opening, closing, booked, now).contains(slot)) {
            throw new IllegalArgumentException(
                    "Choose an available hourly slot within opening hours.");
        }
    }

    public static Color occupancyColor(int bookedSlots, int totalSlots) {
        if (totalSlots <= 0 || bookedSlots < 0 || bookedSlots > totalSlots) {
            throw new IllegalArgumentException("Invalid booking counts.");
        }
        if (bookedSlots == totalSlots) return Color.RED;
        if ((long) bookedSlots * 100 >= (long) totalSlots * 80) return Color.ORANGE;
        if (bookedSlots > 0) return Color.YELLOW;
        return Color.GREEN;
    }

    private static void validateHours(LocalDateTime opening, LocalDateTime closing) {
        Objects.requireNonNull(opening, "opening");
        Objects.requireNonNull(closing, "closing");
        if (!closing.isAfter(opening)
                || opening.getMinute() != 0 || opening.getSecond() != 0
                || opening.getNano() != 0 || closing.getMinute() != 0
                || closing.getSecond() != 0 || closing.getNano() != 0) {
            throw new IllegalArgumentException(
                    "Opening and closing must be whole hours with closing after opening.");
        }
    }
}
