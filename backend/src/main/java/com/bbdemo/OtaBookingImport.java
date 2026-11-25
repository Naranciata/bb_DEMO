package com.bbdemo;

/** OTA guest and amount details needed to create a normal booking record. */
public record OtaBookingImport(
    int guests,
    String guestNome,
    String guestCognome,
    String guestTelefono,
    String guestEmail,
    String orarioArrivo,
    String note,
    Double touristTax,
    Double totalPrice
) { }
