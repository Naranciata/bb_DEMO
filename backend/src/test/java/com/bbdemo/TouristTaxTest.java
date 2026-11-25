package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class TouristTaxTest {
    @Test void computesDirectStayTaxAtFourEurosAndFiftyCentsPerGuestNight() {
        assertEquals(4.50, BookingRepository.calculateDirectTouristTax(1, 1), 0.001);
        assertEquals(27.00, BookingRepository.calculateDirectTouristTax(2, 3), 0.001);
    }

    @Test void requiresAtLeastOneGuestAndOneNight() {
        assertThrows(ValidationException.class, () -> BookingRepository.calculateDirectTouristTax(0, 1));
        assertThrows(ValidationException.class, () -> BookingRepository.calculateDirectTouristTax(1, 0));
    }
}
