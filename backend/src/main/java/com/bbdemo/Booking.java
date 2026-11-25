package com.bbdemo;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record Booking(
    int bookingId,
    String bookingCode,
    int roomId,
    String roomValue,
    int guests,
    LocalDate checkInDate,
    LocalDate checkOutDate,
    int nights,
    double pricePerNight,
    double totalPrice,
    String guestNome,
    String guestCognome,
    String guestTelefono,
    String guestEmail,
    String orarioArrivo,
    String note,
    String status,
    LocalDateTime createdAt,
    Double touristTax,
    String source,
    String checkinStatus
) {
    public Booking(
        int bookingId,
        String bookingCode,
        int roomId,
        String roomValue,
        int guests,
        LocalDate checkInDate,
        LocalDate checkOutDate,
        int nights,
        double pricePerNight,
        double totalPrice,
        String guestNome,
        String guestCognome,
        String guestTelefono,
        String guestEmail,
        String orarioArrivo,
        String note,
        String status,
        LocalDateTime createdAt,
        Double touristTax
    ) {
        this(bookingId, bookingCode, roomId, roomValue, guests, checkInDate, checkOutDate, nights,
             pricePerNight, totalPrice, guestNome, guestCognome, guestTelefono, guestEmail,
             orarioArrivo, note, status, createdAt, touristTax, "DIRECT", "NOT_CHECKED_IN");
    }
}
