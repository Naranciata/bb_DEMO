package com.bbdemo;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlloggiatiExportServiceTest {
    @Test void builds168CharacterLatin1RecordWithExpectedFieldPositions() {
        BookingGuest guest = new BookingGuest(1, 2, "19", "Rossi", "Giulia", "2",
            LocalDate.of(1990, 2, 3), "Roma", "RM", "ITALIA", "ITALIA", "", "", "");
        String row = AlloggiatiExportService.formatRecord(new AlloggiatiExportService.Record(
            guest, LocalDate.of(2031, 6, 7), 3));
        assertEquals(168, row.length());
        assertEquals("19", row.substring(0, 2));
        assertEquals("07/06/2031", row.substring(2, 12));
        assertEquals("03", row.substring(12, 14));
        assertEquals("Rossi", row.substring(14, 64).trim());
        assertEquals("Giulia", row.substring(64, 94).trim());
        assertEquals("2", row.substring(94, 95));
        byte[] file = AlloggiatiExportService.formatFile(List.of(
            new AlloggiatiExportService.Record(guest, LocalDate.of(2031, 6, 7), 3)));
        assertEquals(168, file.length);
        assertEquals(row, new String(file, StandardCharsets.ISO_8859_1));
    }

    @Test void rejectsInvalidLengthsAndUnrepresentableCharacters() {
        BookingGuest valid = new BookingGuest(0, 0, "19", "Rossi", "Giulia", "2",
            LocalDate.of(1990, 2, 3), "Roma", "RM", "ITALIA", "ITALIA", "", "", "");
        assertThrows(ValidationException.class, () -> AlloggiatiExportService.formatRecord(
            new AlloggiatiExportService.Record(valid, LocalDate.of(2031, 6, 7), 31)));
        BookingGuest unsupported = new BookingGuest(0, 0, "19", "Rossi", "名字", "2",
            LocalDate.of(1990, 2, 3), "Roma", "RM", "ITALIA", "ITALIA", "", "", "");
        assertThrows(ValidationException.class, () -> AlloggiatiExportService.formatRecord(
            new AlloggiatiExportService.Record(unsupported, LocalDate.of(2031, 6, 7), 3)));
    }

    @Test void exportsProvinceMappedFromKnownItalianBirthCity() {
        BookingGuest mismatched = new BookingGuest(0, 0, "19", "Rossi", "Giulia", "2",
            LocalDate.of(1990, 2, 3), "Roma", "NA", "IT", "IT", "", "", "");
        String row = AlloggiatiExportService.formatRecord(new AlloggiatiExportService.Record(
            mismatched, LocalDate.of(2031, 6, 7), 3));
        assertEquals("RM", row.substring(114, 116).trim());
    }

    @Test void acceptsNonCapoluogoMunicipalityAndExportsItsProvince() {
        BookingGuest aversa = new BookingGuest(0, 0, "19", "Rossi", "Giulia", "2",
            LocalDate.of(1990, 2, 3), "Aversa", "XX", "IT", "IT", "", "", "");
        String row = AlloggiatiExportService.formatRecord(new AlloggiatiExportService.Record(
            aversa, LocalDate.of(2031, 6, 7), 3));
        assertEquals("CE", row.substring(114, 116).trim());
    }

    @Test void mapsCapuaAndAversaToCasertaIncludingAccentInsensitiveLookup() {
        for (String city : List.of("Capua", "Aversa")) {
            BookingGuest guest = new BookingGuest(0, 0, "19", "Rossi", "Giulia", "2",
                LocalDate.of(1990, 2, 3), city, "XX", "IT", "IT", "", "", "");
            String row = AlloggiatiExportService.formatRecord(new AlloggiatiExportService.Record(
                guest, LocalDate.of(2031, 6, 7), 3));
            assertEquals("CE", row.substring(114, 116).trim(), city);
        }
    }
}
