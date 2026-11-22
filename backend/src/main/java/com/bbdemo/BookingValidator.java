package com.bbdemo;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

public class BookingValidator {

    private static final Set<String> FORBIDDEN_WORDS = new HashSet<>(Arrays.asList(
        "cazzo", "merda", "stronzo", "stronza", "vaffanculo", "idiota", "cretino",
        "imbecille", "puttana", "troia", "bastardo", "bastarda", "coglione", "pirla", "minchia"
    ));

    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-zÀ-ÿ' ]+$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[\\d\\s]{8,25}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern BOOKING_CODE_PATTERN = Pattern.compile("^BK-[0-9A-Z]{6}$");

    public static void validateBooking(Booking booking, Room room, boolean privacyAccepted) {
        if (!privacyAccepted) {
            throw new IllegalArgumentException("È necessario accettare l'informativa sulla Privacy e i Termini di Soggiorno.");
        }

        if (booking.checkInDate() == null || booking.checkOutDate() == null) {
            throw new IllegalArgumentException("Le date di check-in e check-out sono obbligatorie.");
        }

        LocalDate today = LocalDate.now();
        if (booking.checkInDate().isBefore(today)) {
            throw new IllegalArgumentException("La data di check-in non può essere nel passato.");
        }

        if (!booking.checkOutDate().isAfter(booking.checkInDate())) {
            throw new IllegalArgumentException("La data di check-out deve essere successiva alla data di check-in.");
        }

        if (room != null) {
            if (booking.guests() < 1 || booking.guests() > room.maxOccupancy()) {
                throw new IllegalArgumentException(String.format("Il numero di ospiti deve essere compreso tra 1 e %d.", room.maxOccupancy()));
            }
        } else {
            if (booking.guests() < 1) {
                throw new IllegalArgumentException("Il numero di ospiti deve essere almeno 1.");
            }
        }

        validateNameField(booking.guestNome(), "Nome");
        validateNameField(booking.guestCognome(), "Cognome");
        validatePhoneNumber(booking.guestTelefono());
        validateEmail(booking.guestEmail());

        if (booking.bookingCode() == null || !BOOKING_CODE_PATTERN.matcher(booking.bookingCode()).matches()) {
            throw new IllegalArgumentException("Formato codice prenotazione non valido (deve essere BK-[0-9A-Z]{6}).");
        }

        if (booking.orarioArrivo() == null || booking.orarioArrivo().trim().isEmpty()) {
            throw new IllegalArgumentException("Seleziona un orario indicativo di arrivo.");
        }

        validateNotesForForbiddenWords(booking.note());
    }

    public static void validateNameField(String value, String fieldName) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(String.format("Il campo %s è obbligatorio.", fieldName));
        }
        if (!NAME_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(String.format("Il campo %s deve contenere solo lettere, spazi e apostrofi.", fieldName));
        }
        for (String word : value.split("\\s+")) {
            if (FORBIDDEN_WORDS.contains(word.toLowerCase())) {
                throw new IllegalArgumentException(String.format("Il campo %s non è valido.", fieldName));
            }
        }
    }

    public static void validatePhoneNumber(String phoneNumber) {
        if (phoneNumber == null || !PHONE_PATTERN.matcher(phoneNumber).matches()) {
            throw new IllegalArgumentException("Il campo Telefono è obbligatorio e deve contenere un numero valido (minimo 8 cifre).");
        }
        long digitCount = phoneNumber.chars().filter(Character::isDigit).count();
        if (digitCount < 8) {
            throw new IllegalArgumentException("Il numero di telefono deve contenere almeno 8 cifre.");
        }
    }

    public static void validateEmail(String email) {
        if (email == null || !EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("Inserisci un indirizzo email valido.");
        }
    }

    public static void validateNotesForForbiddenWords(String notes) {
        if (notes != null && !notes.trim().isEmpty()) {
            for (String word : notes.split("\\s+")) {
                if (FORBIDDEN_WORDS.contains(word.toLowerCase())) {
                    throw new IllegalArgumentException("Il campo Note contiene termini non consentiti.");
                }
            }
        }
    }
}
