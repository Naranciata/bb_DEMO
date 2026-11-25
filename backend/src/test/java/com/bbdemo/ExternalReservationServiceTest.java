package com.bbdemo;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ExternalReservationServiceTest {
    @AfterEach void clear() { ExternalReservationService.clearForTests(); }

    @Test void importsExternalBlocksAndRejectsOverlapsButAllowsAdjacentStays() {
        LocalDate arrival = LocalDate.of(2031, 6, 10);
        ExternalReservationService.Block block = ExternalReservationService.importBlock(
            4, arrival, arrival.plusDays(2), "booking", "x-1", List.of());
        assertTrue(block.id() > 0);
        assertTrue(ExternalReservationService.overlaps(4, arrival.plusDays(1), arrival.plusDays(3)));
        assertFalse(ExternalReservationService.overlaps(4, arrival.plusDays(2), arrival.plusDays(4)));
        assertThrows(BookingConflictException.class, () -> ExternalReservationService.importBlock(
            4, arrival.plusDays(1), arrival.plusDays(3), "ICAL", null, List.of()));
        assertThrows(ValidationException.class, () -> ExternalReservationService.importBlock(
            4, arrival, arrival.plusDays(1), "DIRECT", null, List.of()));
        assertTrue(ExternalReservationService.deleteBlock(block.id()));
        assertFalse(ExternalReservationService.overlaps(4, arrival, arrival.plusDays(1)));
    }

    @Test void rejectsExternalBlockOverlappingExistingBooking() {
        LocalDate arrival = LocalDate.of(2031, 7, 2);
        Booking booking = new Booking(1, "BK-ABC123", 4, "room", 1, arrival, arrival.plusDays(2),
            2, 100, 200, "Ada", "Lovelace", "", "", "", "", "CONFIRMED", null, 0.0);
        assertThrows(BookingConflictException.class, () -> ExternalReservationService.importBlock(
            4, arrival.plusDays(1), arrival.plusDays(3), "ICAL", null, List.of(booking)));
    }

    @Test void cancelledOtaBookingAndItsLinkedBlockDoNotBlockReimportOnSameDates() {
        LocalDate arrival = LocalDate.of(2031, 8, 12);
        String code = "BK-9GQ1VA";
        Booking cancelled = new Booking(1, code, 4, "room", 2, arrival, arrival.plusDays(3),
            3, 100, 300, "Ada", "Lovelace", "", "", "", "", "CANCELLED", null, 0.0,
            "BOOKING", "NOT_CHECKED_IN");
        ExternalReservationService.importBlock(4, arrival, arrival.plusDays(3), "BOOKING",
            ExternalReservationService.linkedExternalReference(code, "external-1"), List.of());

        ExternalReservationService.deleteBlocksForBookingCode(code);
        assertFalse(ExternalReservationService.overlaps(4, arrival, arrival.plusDays(3)));
        ExternalReservationService.Block replacement = ExternalReservationService.importBlock(
            4, arrival, arrival.plusDays(3), "AIRBNB", "external-2", List.of(cancelled));

        assertNotNull(replacement);
        assertTrue(ExternalReservationService.overlaps(4, arrival, arrival.plusDays(3)));
    }
}
