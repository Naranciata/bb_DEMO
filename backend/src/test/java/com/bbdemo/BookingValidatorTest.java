package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BookingValidatorTest {
    private static final Room ROOM = new Room(1, "CAM-01", "Camera", 100.0, "available", "standard", 2);

    @Test
    void acceptsValidBookingWithoutDatabaseAccess() {
        assertDoesNotThrow(() -> BookingValidator.validateBooking(validBooking(), ROOM, true));
    }

    @Test
    void rejectsMissingDatesInvalidNamesAndUnacceptedPrivacy() {
        Booking missingDates = new Booking(0, "BK-ABC123", 1, null, 1, null, null, 0, 0, 0,
            "Ada", "Lovelace", "+39123456789", "ada@example.test", "18:00", "", "PENDING", null, 0.0);
        Booking invalidName = new Booking(0, "BK-ABC123", 1, null, 1, LocalDate.now().plusDays(1),
            LocalDate.now().plusDays(2), 1, 0, 0, "Ada-1", "Lovelace", "+39123456789",
            "ada@example.test", "18:00", "", "PENDING", null, 0.0);

        assertThrows(IllegalArgumentException.class, () -> BookingValidator.validateBooking(missingDates, ROOM, true));
        assertThrows(IllegalArgumentException.class, () -> BookingValidator.validateBooking(invalidName, ROOM, true));
        assertThrows(IllegalArgumentException.class, () -> BookingValidator.validateBooking(validBooking(), ROOM, false));
    }

    private Booking validBooking() {
        LocalDate checkIn = LocalDate.now().plusDays(1);
        return new Booking(0, "BK-ABC123", 1, null, 1, checkIn, checkIn.plusDays(1), 1, 100, 100,
            "Ada", "Lovelace", "+39123456789", "ada@example.test", "18:00", "Richiesta tranquilla", "PENDING", null, 0.0);
    }
}
