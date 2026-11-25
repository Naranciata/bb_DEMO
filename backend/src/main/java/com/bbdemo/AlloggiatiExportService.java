package com.bbdemo;

import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Builds the fixed-width, 168-character Alloggiati Web file records. */
public final class AlloggiatiExportService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final java.util.Map<String, String> CITY_PROVINCES = java.util.Map.ofEntries(
        java.util.Map.entry("Agrigento", "AG"), java.util.Map.entry("Alessandria", "AL"), java.util.Map.entry("Ancona", "AN"),
        java.util.Map.entry("Aosta", "AO"), java.util.Map.entry("Arezzo", "AR"), java.util.Map.entry("Ascoli Piceno", "AP"),
        java.util.Map.entry("Asti", "AT"), java.util.Map.entry("Avellino", "AV"), java.util.Map.entry("Aversa", "CE"), java.util.Map.entry("Bari", "BA"),
        java.util.Map.entry("Bergamo", "BG"), java.util.Map.entry("Bologna", "BO"), java.util.Map.entry("Bolzano", "BZ"),
        java.util.Map.entry("Brescia", "BS"), java.util.Map.entry("Cagliari", "CA"), java.util.Map.entry("Capua", "CE"), java.util.Map.entry("Catania", "CT"),
        java.util.Map.entry("Catanzaro", "CZ"), java.util.Map.entry("Como", "CO"), java.util.Map.entry("Cosenza", "CS"),
        java.util.Map.entry("Firenze", "FI"), java.util.Map.entry("Foggia", "FG"), java.util.Map.entry("Forlì", "FC"),
        java.util.Map.entry("Genova", "GE"), java.util.Map.entry("Lecce", "LE"), java.util.Map.entry("Livorno", "LI"),
        java.util.Map.entry("Lucca", "LU"), java.util.Map.entry("Milano", "MI"), java.util.Map.entry("Modena", "MO"),
        java.util.Map.entry("Napoli", "NA"), java.util.Map.entry("Padova", "PD"), java.util.Map.entry("Palermo", "PA"),
        java.util.Map.entry("Parma", "PR"), java.util.Map.entry("Perugia", "PG"), java.util.Map.entry("Pescara", "PE"),
        java.util.Map.entry("Pisa", "PI"), java.util.Map.entry("Ravenna", "RA"), java.util.Map.entry("Reggio Calabria", "RC"),
        java.util.Map.entry("Rimini", "RN"), java.util.Map.entry("Roma", "RM"), java.util.Map.entry("Salerno", "SA"),
        java.util.Map.entry("Sassari", "SS"), java.util.Map.entry("Siena", "SI"), java.util.Map.entry("Torino", "TO"),
        java.util.Map.entry("Trento", "TN"), java.util.Map.entry("Trieste", "TS"), java.util.Map.entry("Udine", "UD"),
        java.util.Map.entry("Venezia", "VE"), java.util.Map.entry("Verona", "VR")
    );
    private AlloggiatiExportService() { }

    public record Record(BookingGuest guest, java.time.LocalDate arrival, int nights) { }

    public static String formatRecord(Record record) {
        if (record == null || record.guest() == null || record.arrival() == null)
            throw new ValidationException("Dati ospite o arrivo mancanti per il tracciato Alloggiati.");
        BookingGuest guest = record.guest();
        String type = required(guest.tipoAlloggiato(), "tipo alloggiato");
        if (!java.util.Set.of("16", "17", "18", "19", "20").contains(type))
            throw new ValidationException("Tipo alloggiato non valido (codici ammessi: 16-20).");
        if (record.nights() < 1 || record.nights() > 30)
            throw new ValidationException("La permanenza per Alloggiati Web deve essere compresa tra 1 e 30 giorni.");
        String sex = required(guest.sesso(), "sesso");
        if (!java.util.Set.of("1", "2").contains(sex))
            throw new ValidationException("Il sesso deve essere 1 (maschio) o 2 (femmina).");
        if (guest.dataNascita() == null) throw new ValidationException("Data di nascita ospite mancante.");
        String surname = required(guest.cognome(), "cognome");
        String givenName = required(guest.nome(), "nome");
        String birthState = required(guest.statoNascita(), "stato di nascita");
        String citizenship = required(guest.cittadinanza(), "cittadinanza");
        boolean hasDocumentFields = !type.equals("19") && !type.equals("20");
        String documentType = hasDocumentFields ? required(guest.tipoDocumento(), "tipo documento") : "";
        String documentNumber = hasDocumentFields ? required(guest.numeroDocumento(), "numero documento") : "";
        String issuePlace = hasDocumentFields ? required(guest.luogoRilascioDocumento(), "luogo rilascio documento") : "";

        String line = field(type, 2, "tipo alloggiato")
            + field(DATE.format(record.arrival()), 10, "data arrivo")
            + String.format(java.util.Locale.ROOT, "%02d", record.nights())
            + field(surname, 50, "cognome")
            + field(givenName, 30, "nome")
            + sex
            + field(DATE.format(guest.dataNascita()), 10, "data nascita")
            + field(value(guest.comuneNascita()), 9, "comune nascita")
            + field(birthProvince(guest), 2, "provincia nascita")
            + field(birthState, 9, "stato nascita")
            + field(citizenship, 9, "cittadinanza")
            + field(documentType, 5, "tipo documento")
            + field(documentNumber, 20, "numero documento")
            + field(issuePlace, 9, "luogo rilascio documento");
        if (line.length() != 168) throw new IllegalStateException("Record Alloggiati non lungo 168 caratteri.");
        CharsetEncoder encoder = StandardCharsets.ISO_8859_1.newEncoder();
        if (!encoder.canEncode(line)) throw new ValidationException("Il record contiene caratteri non rappresentabili in ISO-8859-1.");
        return line;
    }

    public static byte[] formatFile(List<Record> records) {
        String text = records.stream().map(AlloggiatiExportService::formatRecord)
            .collect(java.util.stream.Collectors.joining("\r\n"));
        return text.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static String required(String text, String label) {
        String value = value(text);
        if (value.isBlank()) throw new ValidationException("Campo obbligatorio mancante nel tracciato: " + label + ".");
        return value;
    }
    private static String value(String text) {
        return text == null ? "" : text.trim().replace('\r', ' ').replace('\n', ' ');
    }
    private static String birthProvince(BookingGuest guest) {
        if ("IT".equalsIgnoreCase(value(guest.statoNascita())) || "ITALIA".equalsIgnoreCase(value(guest.statoNascita())) || "100".equals(value(guest.statoNascita()))) {
            String city = normalizeCity(value(guest.comuneNascita()));
            String mapped = CITY_PROVINCES.entrySet().stream()
                .filter(entry -> normalizeCity(entry.getKey()).equals(city))
                .map(java.util.Map.Entry::getValue).findFirst().orElse(null);
            if (mapped != null) return mapped;
        }
        return value(guest.provinciaNascita());
    }
    private static String normalizeCity(String city) {
        return java.text.Normalizer.normalize(city, java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT);
    }
    private static String field(String text, int length, String label) {
        String value = value(text);
        if (value.length() > length) throw new ValidationException("Il campo " + label + " supera " + length + " caratteri.");
        return value + " ".repeat(length - value.length());
    }
}
