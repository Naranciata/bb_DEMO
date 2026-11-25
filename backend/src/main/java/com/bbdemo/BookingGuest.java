package com.bbdemo;

import java.time.LocalDate;

/** Alloggiati Web guest data associated with a booking. */
public record BookingGuest(
    int guestId,
    int bookingId,
    String tipoAlloggiato,
    String cognome,
    String nome,
    String sesso,
    LocalDate dataNascita,
    String comuneNascita,
    String provinciaNascita,
    String statoNascita,
    String cittadinanza,
    String tipoDocumento,
    String numeroDocumento,
    String luogoRilascioDocumento
) { }
