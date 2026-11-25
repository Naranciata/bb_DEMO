package com.bbdemo;

import java.util.Locale;
import java.util.Set;

/** Demo check-in transitions and privacy-safe Alloggiati Web export preview. */
public final class CheckinService {
    private static final Set<String> STATUSES = Set.of("NOT_CHECKED_IN", "DOCUMENTS_VERIFIED", "CHECKED_IN");

    private CheckinService() { }

    public static String normalizeStatus(String status) {
        String value = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(value)) throw new ValidationException("Stato check-in non valido.");
        return value;
    }

    public static String alloggiatiPreview(Booking booking) {
        if (booking == null) throw new ValidationException("Prenotazione non trovata.");
        return "SIMULAZIONE ALLOGGIATI WEB\n"
            + "Codice prenotazione: " + safe(booking.bookingCode()) + "\n"
            + "Ospite: " + safe(booking.guestNome()) + " " + safe(booking.guestCognome()) + "\n"
            + "Arrivo: " + (booking.checkInDate() == null ? "" : booking.checkInDate()) + "\n"
            + "Partenza: " + (booking.checkOutDate() == null ? "" : booking.checkOutDate()) + "\n"
            + "Stato: " + normalizeStatus(booking.checkinStatus()) + "\n"
            + "Documenti: verifica simulata; nessun numero o scansione memorizzati.\n";
    }

    private static String safe(String value) { return value == null ? "" : value.replace("\n", " ").replace("\r", " "); }
}
