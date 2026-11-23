package com.bbdemo;

import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Supplier;

public class BookingRepository {
    private Connection connection;
    private final Supplier<Connection> connectionSupplier;
    private Connection retryConnection;
    private int operationDepth;

    public BookingRepository(Connection connection) {
        this(connection, DatabaseConfig::getConnection);
    }

    BookingRepository(Connection connection, Supplier<Connection> connectionSupplier) {
        this.connection = connection;
        this.connectionSupplier = connectionSupplier;
    }

    public List<Room> findAllRooms() throws SQLException {
        return withRetry(this::findAllRoomsOnce);
    }

    private List<Room> findAllRoomsOnce() throws SQLException {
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
        return withRetry(() -> findRoomByIdOnce(roomId));
    }

    private Room findRoomByIdOnce(int roomId) throws SQLException {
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
        return withRetry(this::findAllBookingsOnce);
    }

    private List<Booking> findAllBookingsOnce() throws SQLException {
        List<Booking> bookings = new ArrayList<>();
        String query = "SELECT booking_id, booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, tourist_tax, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note, status, created_at FROM bookings ORDER BY booking_id DESC";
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
                    rs.getString("status"),
                    rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toLocalDateTime() : null,
                    rs.getDouble("tourist_tax")
                ));
            }
        }
        return bookings;
    }

    public void saveBooking(Booking booking, boolean privacyAccepted) throws SQLException {
        withRetry(() -> { saveBookingOnce(booking, privacyAccepted); return null; });
    }

    private void saveBookingOnce(Booking booking, boolean privacyAccepted) throws SQLException {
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
        double touristTax = booking.touristTax() == null ? 0 : booking.touristTax();
        validateTouristTax(touristTax);
        double totalPrice = nights * pricePerNight + touristTax;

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
            String insertQuery = "INSERT INTO bookings (booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, tourist_tax, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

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
                insertStmt.setDouble(10, touristTax);
                insertStmt.setString(11, booking.guestNome());
                insertStmt.setString(12, booking.guestCognome());
                insertStmt.setString(13, booking.guestTelefono());
                insertStmt.setString(14, booking.guestEmail());
                insertStmt.setString(15, booking.orarioArrivo());
                insertStmt.setString(16, booking.note());
                insertStmt.setString(17, "PENDING");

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

    public Booking findBookingByCode(String code) throws SQLException {
        return findAllBookings().stream().filter(b -> b.bookingCode().equals(code)).findFirst().orElse(null);
    }

    public boolean updateBooking(String code, Booking changes) throws SQLException {
        return withRetry(() -> updateBookingOnce(code, changes));
    }

    private boolean updateBookingOnce(String code, Booking changes) throws SQLException {
        Booking existing = findBookingByCode(code);
        if (existing == null) return false;
        int roomId = changes.roomId() > 0 ? changes.roomId() : existing.roomId();
        Room room = findRoomById(roomId);
        if (room == null) throw new RoomNotFoundException("Camera non trovata.");
        if ("maintenance".equalsIgnoreCase(room.status())) throw new RoomUnavailableException("La camera è in manutenzione.");
        LocalDate in = changes.checkInDate() != null ? changes.checkInDate() : existing.checkInDate();
        LocalDate out = changes.checkOutDate() != null ? changes.checkOutDate() : existing.checkOutDate();
        if (in == null || out == null || !out.isAfter(in)) throw new ValidationException("Intervallo date non valido.");
        String status = validStatus(changes.status() != null ? changes.status() : existing.status());
        String previousStatus = existing.status() == null ? "PENDING" : existing.status().toUpperCase(java.util.Locale.ROOT);
        if ("CONFIRMED".equals(status) && !"PAYMENT_PENDING".equals(previousStatus) && !"CONFIRMED".equals(previousStatus)) {
            throw new ValidationException("Genera prima il link di pagamento prima di confermare la prenotazione come pagata.");
        }
        if ("PAYMENT_PENDING".equals(status) && !"PAYMENT_PENDING".equals(previousStatus)) {
            throw new ValidationException("Lo stato di pagamento si aggiorna generando il link di pagamento.");
        }
        double touristTax = changes.touristTax() != null ? changes.touristTax() : (existing.touristTax() == null ? 0 : existing.touristTax());
        validateTouristTax(touristTax);
        long nights = ChronoUnit.DAYS.between(in, out);
        String overlap = "SELECT COUNT(*) FROM bookings WHERE room_id=? AND booking_code<>? AND check_in_date<? AND check_out_date>?";
        boolean auto = connection.getAutoCommit(); connection.setAutoCommit(false);
        try {
            try (PreparedStatement p = connection.prepareStatement(overlap)) {
                p.setInt(1, roomId); p.setString(2, code); p.setDate(3, Date.valueOf(out)); p.setDate(4, Date.valueOf(in));
                try (ResultSet rs = p.executeQuery()) { if (rs.next() && rs.getInt(1)>0) throw new BookingConflictException("La camera risulta già prenotata nel periodo scelto."); }
            }
            String sql = "UPDATE bookings SET room_id=?, room_value=?, check_in_date=?, check_out_date=?, nights=?, price_per_night=?, tourist_tax=?, total_price=?, orario_arrivo=?, note=?, status=? WHERE booking_code=?";
            try (PreparedStatement p=connection.prepareStatement(sql)) {
                p.setInt(1,roomId); p.setString(2,room.roomCode()); p.setDate(3,Date.valueOf(in)); p.setDate(4,Date.valueOf(out)); p.setLong(5,nights); p.setDouble(6,room.pricePerNight()); p.setDouble(7,touristTax); p.setDouble(8,nights*room.pricePerNight()+touristTax);
                p.setString(9,changes.orarioArrivo()!=null?changes.orarioArrivo():existing.orarioArrivo()); p.setString(10,changes.note()!=null?changes.note():existing.note()); p.setString(11,status); p.setString(12,code);
                boolean found=p.executeUpdate()>0; connection.commit(); return found;
            }
        } catch (SQLException | RuntimeException e) { connection.rollback(); throw e; }
        finally { connection.setAutoCommit(auto); }
    }

    public boolean updateStatus(String code, String status) throws SQLException {
        String normalized = validStatus(status);
        return withRetry(() -> {
            if ("CONFIRMED".equals(normalized)) {
                Booking current = findBookingByCode(code);
                if (current == null) return false;
                String currentStatus = current.status() == null ? "PENDING" : current.status().toUpperCase(java.util.Locale.ROOT);
                if (!"PAYMENT_PENDING".equals(currentStatus) && !"CONFIRMED".equals(currentStatus)) {
                    throw new ValidationException("Genera prima il link di pagamento prima di confermare la prenotazione come pagata.");
                }
            }
            return updateStatusOnce(code, normalized);
        });
    }
    private boolean updateStatusOnce(String code, String status) throws SQLException {
        String normalized=validStatus(status);
        try (PreparedStatement p=connection.prepareStatement("UPDATE bookings SET status=? WHERE booking_code=?")) { p.setString(1,normalized); p.setString(2,code); return p.executeUpdate()>0; }
    }
    public boolean deleteBooking(String code) throws SQLException {
        return withRetry(() -> deleteBookingOnce(code));
    }
    private boolean deleteBookingOnce(String code) throws SQLException {
        try (PreparedStatement p=connection.prepareStatement("DELETE FROM bookings WHERE booking_code=?")) { p.setString(1,code); return p.executeUpdate()>0; }
    }
    private String validStatus(String status) {
        if (status == null) return "PENDING";
        String value=status.toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("PENDING","PAYMENT_PENDING","CONFIRMED","CANCELLED").contains(value)) throw new ValidationException("Stato non valido.");
        return value;
    }

    private void validateTouristTax(double amount) {
        if (!Double.isFinite(amount) || amount < 0) throw new ValidationException("La tassa di soggiorno deve essere un importo valido e non negativo.");
    }

    @FunctionalInterface private interface SqlOperation<T> { T run() throws SQLException; }

    private <T> T withRetry(SqlOperation<T> operation) throws SQLException {
        boolean outer = operationDepth++ == 0;
        try {
            try {
                ensureConnection();
                return operation.run();
            } catch (SQLException first) {
                if (!outer || !DatabaseConfig.isConnectionFailure(first)) throw first;
                discardConnection();
                connection = connectionSupplier.get();
                retryConnection = connection;
                try {
                    return operation.run();
                } catch (SQLException retryFailure) {
                    retryFailure.addSuppressed(first);
                    throw retryFailure;
                }
            }
        } finally {
            operationDepth--;
            if (outer && retryConnection != null) {
                try { retryConnection.close(); } catch (SQLException ignored) { }
                retryConnection = null;
            }
        }
    }

    private void ensureConnection() throws SQLException {
        if (connection == null || connection.isClosed() || !connection.isValid(2)) {
            connection = connectionSupplier.get();
        }
    }

    private void discardConnection() {
        try { if (connection != null && !connection.isClosed()) connection.close(); } catch (SQLException ignored) { }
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
