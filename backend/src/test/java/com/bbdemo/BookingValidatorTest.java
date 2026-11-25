package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;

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

    @Test
    void validatesOccupancyAgainstDestinationRoomCapacity() {
        assertDoesNotThrow(() -> BookingValidator.validateGuestCapacity(2, ROOM));
        ValidationException tooMany = assertThrows(ValidationException.class,
            () -> BookingValidator.validateGuestCapacity(3, ROOM));
        assertEquals("La camera Camera può ospitare al massimo 2 ospiti, ma la prenotazione ne indica 3.", tooMany.getMessage());
        assertThrows(ValidationException.class, () -> BookingValidator.validateGuestCapacity(0, ROOM));
    }

    @Test
    void explicitCapacityBypassDoesNotAllowInvalidGuestCount() {
        assertDoesNotThrow(() -> BookingValidator.validateGuestCapacity(3, ROOM, true));
        assertThrows(ValidationException.class, () -> BookingValidator.validateGuestCapacity(0, ROOM, true));
    }

    private Booking validBooking() {
        LocalDate checkIn = LocalDate.now().plusDays(1);
        return new Booking(0, "BK-ABC123", 1, null, 1, checkIn, checkIn.plusDays(1), 1, 100, 100,
            "Ada", "Lovelace", "+39123456789", "ada@example.test", "18:00", "Richiesta tranquilla", "PENDING", null, 0.0);
    }
}
