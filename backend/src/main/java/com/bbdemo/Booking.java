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
    Double touristTax
) {}
