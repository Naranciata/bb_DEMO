package com.bbdemo;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;

public class SmokeTest {

    public static void main(String[] args) {
        System.out.println("=== Inizio Smoke Test per il Backend B&B ===");

        Connection connection = null;
        try {
            // 1) Test della connessione tramite DatabaseConfig
            System.out.println("[PASSAGGIO 1] Test della connessione al database tramite DatabaseConfig...");
            connection = DatabaseConfig.getConnection();
            if (connection != null && !connection.isClosed()) {
                System.out.println(">>> Connessione stabilita con successo! (Database: " + connection.getCatalog() + ")");
            } else {
                throw new SQLException("La connessione al database è null o chiusa.");
            }

            BookingRepository repo = new BookingRepository(connection);

            // 2) Verifica della lettura delle camere da rooms
            System.out.println("\n[PASSAGGIO 2] Verifica della lettura delle camere dalla tabella rooms...");
            Room room = repo.findRoomById(1);
            if (room != null) {
                System.out.println(">>> Camera trovata con successo: ID = " + room.roomId() + ", Nome = " + room.roomName() + ", Prezzo = " + room.pricePerNight());
            } else {
                throw new IllegalStateException("Nessuna camera trovata con ID 1 nella tabella rooms.");
            }

            // 3) Test del salvataggio di una prenotazione valida e verifica della sovrapposizione date
            System.out.println("\n[PASSAGGIO 3A] Test del salvataggio di una prenotazione valida...");
            LocalDate checkIn = LocalDate.now().plusDays(20);
            LocalDate checkOut = LocalDate.now().plusDays(25);
            String bookingCode = "BK-TEST01";

            Booking validBooking = new Booking(
                0,
                bookingCode,
                1,
                room.roomCode(),
                2,
                checkIn,
                checkOut,
                5,
                room.pricePerNight(),
                5 * room.pricePerNight(),
                "Mario",
                "Rossi",
                "+393331234567",
                "mario.rossi@example.com",
                "15:00",
                "Smoke test booking",
                "PENDING",
                null,
                0.0
            );

            repo.saveBooking(validBooking, true);
            System.out.println(">>> Prenotazione valida salvata con successo con codice: " + bookingCode);

            System.out.println("\n[PASSAGGIO 3B] Verifica del controllo di sovrapposizione date su date coincidenti/sovrapposte...");
            // Tentativo di prenotare la stessa camera con date sovrapposte (es. check-in nel mezzo)
            LocalDate overlapCheckIn = LocalDate.now().plusDays(22);
            LocalDate overlapCheckOut = LocalDate.now().plusDays(27);
            String overlapBookingCode = "BK-TEST02";

            Booking overlappingBooking = new Booking(
                0,
                overlapBookingCode,
                1,
                room.roomCode(),
                2,
                overlapCheckIn,
                overlapCheckOut,
                5,
                room.pricePerNight(),
                5 * room.pricePerNight(),
                "Luigi",
                "Verdi",
                "+393337654321",
                "luigi.verdi@example.com",
                "16:00",
                "Overlapping test booking",
                "PENDING",
                null,
                0.0
            );

            try {
                repo.saveBooking(overlappingBooking, true);
                System.err.println(">>> ERRORE: La sovrapposizione non è stata intercettata!");
                System.exit(1);
            } catch (IllegalStateException | SQLException e) {
                System.out.println(">>> Controllo sovrapposizione superato con successo! Eccezione intercettata correttamente: " + e.getMessage());
            }

            System.out.println("\n=== Tutti gli Smoke Test sono stati completati con successo! ===");

        } catch (Exception e) {
            System.err.println("\n*** ERRORE DURANTE LO SMOKE TEST ***");
            e.printStackTrace();
            System.exit(1);
        } finally {
            if (connection != null) {
                try {
                    connection.close();
                    System.out.println("Connessione al database chiusa.");
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }
        }
    }
}
