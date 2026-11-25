package test;

import ie.tus.carpark.ParkingSchedule;
import java.awt.Color;
import java.time.LocalDateTime;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class ParkingScheduleTest {
    // Example hours; actual campus hours will be supplied by configuration.
    private final LocalDateTime opening = LocalDateTime.of(2026, 12, 1, 8, 0);
    private final LocalDateTime closing = opening.withHour(18);

    @Test
    public void slotsAreHourlyAndEndByClosing() {
        var slots = ParkingSchedule.availableSlots(opening, closing, Set.of(), opening);
        assertEquals(10, slots.size());
        assertEquals(opening, slots.get(0));
        assertEquals(closing.minusHours(1), slots.get(9));
        assertFalse(slots.contains(closing));
    }

    @Test
    public void bookedAndPastSlotsAreExcluded() {
        var slots = ParkingSchedule.availableSlots(opening, closing,
                Set.of(opening.plusHours(2)), opening.plusMinutes(30));
        assertEquals(8, slots.size());
        assertEquals(opening.plusHours(1), slots.get(0));
        assertFalse(slots.contains(opening.plusHours(2)));
    }

    @Test
    public void fullBayHasNoAvailableSlots() {
        var all = Set.copyOf(ParkingSchedule.availableSlots(
                opening, closing, Set.of(), opening));
        assertTrue(ParkingSchedule.availableSlots(opening, closing, all, opening).isEmpty());
    }

    @Test
    public void rejectsInvalidOrOccupiedSlot() {
        for (var slot : new LocalDateTime[] {
                opening.minusHours(1), closing, opening.plusMinutes(30) }) {
            assertThrows(IllegalArgumentException.class, () ->
                ParkingSchedule.validateSlot(opening, closing, slot, Set.of(), opening));
        }
        assertThrows(IllegalArgumentException.class, () ->
            ParkingSchedule.validateSlot(opening, closing, opening, Set.of(opening), opening));
        assertThrows(IllegalArgumentException.class, () ->
            ParkingSchedule.validateSlot(opening, closing, opening,
                    Set.of(), opening.plusMinutes(1)));
    }

    @Test
    public void adjacentSlotsCanBeBooked() {
        ParkingSchedule.validateSlot(opening, closing, opening.plusHours(1),
                Set.of(opening), opening);
    }

    @Test
    public void coloursReflectDailyBookings() {
        assertEquals(Color.GREEN, ParkingSchedule.occupancyColor(0, 10));
        assertEquals(Color.YELLOW, ParkingSchedule.occupancyColor(1, 10));
        assertEquals(Color.YELLOW, ParkingSchedule.occupancyColor(7, 10));
        assertEquals(Color.ORANGE, ParkingSchedule.occupancyColor(8, 10));
        assertEquals(Color.ORANGE, ParkingSchedule.occupancyColor(9, 10));
        assertEquals(Color.RED, ParkingSchedule.occupancyColor(10, 10));
    }
}
