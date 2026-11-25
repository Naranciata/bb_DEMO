package com.bbdemo;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CheckinServiceTest {
    @Test void supportsSimulatedStatesAndPrivacySafeAlloggiatiPreview() {
        assertEquals("DOCUMENTS_VERIFIED", CheckinService.normalizeStatus("documents_verified"));
        Booking booking = new Booking(1, "BK-ABC123", 3, "room", 2,
            LocalDate.of(2031, 8, 1), LocalDate.of(2031, 8, 3), 2, 90, 180,
            "Ada", "Lovelace", "", "", "", "", "CONFIRMED", null, 0.0,
            "BOOKING", "DOCUMENTS_VERIFIED");
        String preview = CheckinService.alloggiatiPreview(booking);
        assertTrue(preview.contains("SIMULAZIONE ALLOGGIATI WEB"));
        assertTrue(preview.contains("DOCUMENTS_VERIFIED"));
        assertTrue(preview.contains("nessun numero o scansione memorizzati"));
        assertFalse(preview.contains("documentNumber"));
        assertThrows(ValidationException.class, () -> CheckinService.normalizeStatus("INVALID"));
    }
}
