package com.bbdemo;

import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.ArrayList;

public class BookingRepository {
    private final Connection connection;

    public BookingRepository(Connection connection) {
        this.connection = connection;
    }

    public List<Room> findAllRooms() throws SQLException {
        List<Room> rooms = new ArrayList<>();
        String query = "SELECT room_id, room_code, room_name, price_per_night, status, category, max_occupancy FROM rooms";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                rooms.add(new Room(
                    rs.getInt("room_id"),
                    rs.getString("room_code"),
                    rs.getString("room_name"),
                    rs.getDouble("price_per_night"),
                    rs.getString("status"),
                    rs.getString("category"),
                    rs.getInt("max_occupancy")
                ));
            }
        }
        return rooms;
    }

    public Room findRoomById(int roomId) throws SQLException {
        String query = "SELECT room_id, room_code, room_name, price_per_night, status, category, max_occupancy FROM rooms WHERE room_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, roomId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new Room(
                        rs.getInt("room_id"),
                        rs.getString("room_code"),
                        rs.getString("room_name"),
                        rs.getDouble("price_per_night"),
                        rs.getString("status"),
                        rs.getString("category"),
                        rs.getInt("max_occupancy")
                    );
                }
            }
        }
        return null;
    }

    public List<Booking> findAllBookings() throws SQLException {
        List<Booking> bookings = new ArrayList<>();
        String query = "SELECT booking_id, booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note, created_at FROM bookings ORDER BY booking_id DESC";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                bookings.add(new Booking(
                    rs.getInt("booking_id"),
                    rs.getString("booking_code"),
                    rs.getInt("room_id"),
                    rs.getString("room_value"),
                    rs.getInt("guests"),
                    rs.getDate("check_in_date") != null ? rs.getDate("check_in_date").toLocalDate() : null,
                    rs.getDate("check_out_date") != null ? rs.getDate("check_out_date").toLocalDate() : null,
                    rs.getInt("nights"),
                    rs.getDouble("price_per_night"),
                    rs.getDouble("total_price"),
                    rs.getString("guest_nome"),
                    rs.getString("guest_cognome"),
                    rs.getString("guest_telefono"),
                    rs.getString("guest_email"),
                    rs.getString("orario_arrivo"),
                    rs.getString("note"),
                    rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toLocalDateTime() : null
                ));
            }
        }
        return bookings;
    }

    public void saveBooking(Booking booking, boolean privacyAccepted) throws SQLException {
        Room room = findRoomById(booking.roomId());
        if (room == null) {
            throw new RoomNotFoundException("Camera non trovata nel database (ID: " + booking.roomId() + ").");
        }

        if ("maintenance".equalsIgnoreCase(room.status())) {
            throw new RoomUnavailableException("La camera selezionata è attualmente in manutenzione e non è prenotabile.");
        }

        // Validate booking data using BookingValidator
        BookingValidator.validateBooking(booking, room, privacyAccepted);

        long nights = ChronoUnit.DAYS.between(booking.checkInDate(), booking.checkOutDate());
        if (nights <= 0) {
            throw new ValidationException("La data di check-out deve essere successiva alla data di check-in.");
        }
        double pricePerNight = room.pricePerNight();
        double totalPrice = nights * pricePerNight;

        String checkOverlapQuery = "SELECT COUNT(*) FROM bookings WHERE room_id = ? AND check_in_date < ? AND check_out_date > ?";

        boolean originalAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);

        try {
            // Check overlap
            try (PreparedStatement overlapStmt = connection.prepareStatement(checkOverlapQuery)) {
                overlapStmt.setInt(1, booking.roomId());
                overlapStmt.setDate(2, java.sql.Date.valueOf(booking.checkOutDate()));
                overlapStmt.setDate(3, java.sql.Date.valueOf(booking.checkInDate()));

                try (ResultSet rs = overlapStmt.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        throw new BookingConflictException("La camera selezionata risulta già prenotata nel periodo scelto.");
                    }
                }
            }

            // Insert booking with all NOT NULL columns
            String insertQuery = "INSERT INTO bookings (booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (PreparedStatement insertStmt = connection.prepareStatement(insertQuery)) {
                insertStmt.setString(1, booking.bookingCode());
                insertStmt.setInt(2, booking.roomId());
                insertStmt.setString(3, room.roomCode());
                insertStmt.setInt(4, booking.guests());
                insertStmt.setDate(5, java.sql.Date.valueOf(booking.checkInDate()));
                insertStmt.setDate(6, java.sql.Date.valueOf(booking.checkOutDate()));
                insertStmt.setInt(7, (int) nights);
                insertStmt.setDouble(8, pricePerNight);
                insertStmt.setDouble(9, totalPrice);
                insertStmt.setString(10, booking.guestNome());
                insertStmt.setString(11, booking.guestCognome());
                insertStmt.setString(12, booking.guestTelefono());
                insertStmt.setString(13, booking.guestEmail());
                insertStmt.setString(14, booking.orarioArrivo());
                insertStmt.setString(15, booking.note());

                insertStmt.executeUpdate();
            }

            connection.commit();
        } catch (SQLException | RuntimeException e) {
            try {
                connection.rollback();
            } catch (SQLException ex) {
                e.addSuppressed(ex);
            }
            throw e;
        } finally {
            try {
                connection.setAutoCommit(originalAutoCommit);
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }

    public void rollback() {
        try {
            if (connection != null) {
                connection.rollback();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
