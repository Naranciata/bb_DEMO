package com.bbdemo;

import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.ArrayList;
import java.util.function.Supplier;
import java.math.BigDecimal;

public class BookingRepository {
    private static final BigDecimal DIRECT_TOURIST_TAX_PER_GUEST_PER_NIGHT = new BigDecimal("4.50");
    public record BusyPeriod(int roomId, LocalDate checkIn, LocalDate checkOut, String source, String reference) { }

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
        String query = "SELECT r.room_id, r.room_code, r.room_name, r.price_per_night, r.current_price, r.base_price, r.status, r.category, r.max_occupancy, (SELECT COUNT(*) FROM rooms x WHERE x.category=r.category AND x.status NOT IN ('maintenance')) total_units, (SELECT COUNT(*) FROM rooms x WHERE x.category=r.category AND x.status NOT IN ('maintenance') AND NOT EXISTS (SELECT 1 FROM bookings b WHERE b.room_id=x.room_id AND b.status IN ('CONFIRMED','PAYMENT_PENDING') AND b.check_in_date < DATE_ADD(CURDATE(), INTERVAL 1 DAY) AND b.check_out_date > CURDATE()) AND NOT EXISTS (SELECT 1 FROM ota_blocks o WHERE o.room_id=x.room_id AND o.check_in < DATE_ADD(CURDATE(), INTERVAL 1 DAY) AND o.check_out > CURDATE())) available_units FROM rooms r";
        try (Statement stmt = connection.createStatement(); ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                rooms.add(new Room(
                    rs.getInt("room_id"),
                    rs.getString("room_code"),
                    rs.getString("room_name"),
                    rs.getDouble("price_per_night"), rs.getDouble("current_price"),
                    rs.getObject("base_price") == null ? null : rs.getDouble("base_price"), rs.getInt("available_units"), rs.getInt("total_units"),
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
        String query = "SELECT room_id, room_code, room_name, price_per_night, current_price, base_price, status, category, max_occupancy FROM rooms WHERE room_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, roomId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new Room(
                        rs.getInt("room_id"),
                        rs.getString("room_code"),
                        rs.getString("room_name"),
                        rs.getDouble("price_per_night"), rs.getDouble("current_price"),
                        rs.getObject("base_price") == null ? null : rs.getDouble("base_price"), 0, 1,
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
        String query = "SELECT booking_id, booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, tourist_tax, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note, status, created_at, source, checkin_status FROM bookings ORDER BY booking_id DESC";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                String src = rs.getString("source");
                String chk = rs.getString("checkin_status");
                int roomId = rs.getInt("room_id");
                if (rs.wasNull()) roomId = 0;
                bookings.add(new Booking(
                    rs.getInt("booking_id"),
                    rs.getString("booking_code"),
                    roomId,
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
                    rs.getDouble("tourist_tax"),
                    src != null ? src : "DIRECT",
                    chk != null ? chk : "NOT_CHECKED_IN"
                ));
            }
        }
        return bookings;
    }

    public List<ExternalReservationService.Block> findAllOtaBlocks() throws SQLException {
        return withRetry(this::findAllOtaBlocksOnce);
    }

    public ExternalReservationService.Block findOtaBlockById(int id) throws SQLException {
        return withRetry(() -> {
            String sql = "SELECT id, room_id, source, external_ref, check_in, check_out FROM ota_blocks WHERE id=?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setInt(1, id);
                try (ResultSet rs = statement.executeQuery()) {
                    if (!rs.next()) return null;
                    return new ExternalReservationService.Block(rs.getInt("id"), rs.getInt("room_id"),
                        rs.getDate("check_in").toLocalDate(), rs.getDate("check_out").toLocalDate(),
                        rs.getString("source"), rs.getString("external_ref"));
                }
            }
        });
    }

    private List<ExternalReservationService.Block> findAllOtaBlocksOnce() throws SQLException {
        List<ExternalReservationService.Block> blocks = new ArrayList<>();
        String sql = "SELECT id, room_id, source, external_ref, check_in, check_out FROM ota_blocks ORDER BY check_in, id";
        try (Statement statement = connection.createStatement(); ResultSet rs = statement.executeQuery(sql)) {
            while (rs.next()) {
                blocks.add(new ExternalReservationService.Block(rs.getInt("id"), rs.getInt("room_id"),
                    rs.getDate("check_in").toLocalDate(), rs.getDate("check_out").toLocalDate(),
                    rs.getString("source"), rs.getString("external_ref")));
            }
        }
        return blocks;
    }

    public ExternalReservationService.Block importOtaBlock(int roomId, LocalDate checkIn, LocalDate checkOut,
                                                             String source, String externalRef) throws SQLException {
        if ("OUT_OF_ORDER".equalsIgnoreCase(source)) return createOutOfOrderBlock(roomId, checkIn, checkOut);
        return importOtaBooking(roomId, checkIn, checkOut, source, externalRef, null);
    }

    public ExternalReservationService.Block createOutOfOrderBlock(int roomId, LocalDate in, LocalDate out) throws SQLException {
        return createOutOfOrderBlock(roomId, in, out, null);
    }

    public ExternalReservationService.Block createOutOfOrderBlock(int roomId, LocalDate in, LocalDate out, String note) throws SQLException {
        if (roomId < 1 || in == null || out == null || !out.isAfter(in)) throw new ValidationException("Camera e date del blocco non valide.");
        String externalRef = note == null || note.isBlank() || "OOO:".equals(note) ? "OOO" : note.startsWith("OOO:") ? note.trim() : "OOO:" + note.trim();
        if (externalRef.length() > 150) throw new ValidationException("La nota del blocco non può superare 146 caratteri.");
        return withRetry(() -> {
            if (findRoomById(roomId) == null) throw new RoomNotFoundException("Camera non trovata.");
            ensureNoOverlap(roomId, in, out, null);
            String sql = "INSERT INTO ota_blocks (room_id,source,external_ref,check_in,check_out) VALUES (?,'OUT_OF_ORDER',?,?,?)";
            try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                st.setInt(1, roomId); st.setString(2, externalRef); st.setDate(3, Date.valueOf(in)); st.setDate(4, Date.valueOf(out)); st.executeUpdate();
                try (ResultSet keys = st.getGeneratedKeys()) { keys.next(); return new ExternalReservationService.Block(keys.getInt(1), roomId, in, out, "OUT_OF_ORDER", externalRef); }
            }
        });
    }

    public ExternalReservationService.Block importOtaBooking(int roomId, LocalDate checkIn, LocalDate checkOut,
            String source, String externalRef, OtaBookingImport details) throws SQLException {
        if (roomId < 1 || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn))
            throw new ValidationException("Camera e intervallo date non validi.");
        String normalizedSource = ExternalReservationService.normalizeSource(source);
        if (externalRef != null && externalRef.length() > 130)
            throw new ValidationException("Il riferimento esterno non può superare 150 caratteri.");
        synchronized (ExternalReservationService.lock()) {
            return withRetry(() -> importOtaBlockOnce(roomId, checkIn, checkOut, normalizedSource, externalRef, details));
        }
    }

    private ExternalReservationService.Block importOtaBlockOnce(int roomId, LocalDate checkIn, LocalDate checkOut,
            String source, String externalRef, OtaBookingImport details) throws SQLException {
        Room room = findRoomByIdOnce(roomId);
        if (room == null) throw new RoomNotFoundException("Camera non trovata.");
        boolean originalAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            ensureNoOverlap(roomId, checkIn, checkOut, null);
            String bookingCode = generateBookingCode();
            int nights = (int) ChronoUnit.DAYS.between(checkIn, checkOut);
            int guests = details == null || details.guests() < 1 ? 1 : details.guests();
            String firstName = clean(details == null ? null : details.guestNome(), clean(externalRef, "Ospite OTA", 100), 100);
            String lastName = clean(details == null ? null : details.guestCognome(), "", 100);
            String phone = clean(details == null ? null : details.guestTelefono(), "", 25);
            String email = clean(details == null ? null : details.guestEmail(), "ota-" + bookingCode.toLowerCase(java.util.Locale.ROOT) + "@example.invalid", 255);
            String arrival = clean(details == null ? null : details.orarioArrivo(), "Non specificato", 50);
            String note = details == null ? null : details.note();
            double tax = details == null || details.touristTax() == null ? 0 : details.touristTax();
            validateTouristTax(tax);
            BigDecimal stayTotal;
            if (details != null && details.totalPrice() != null) {
                stayTotal = BigDecimal.valueOf(details.totalPrice());
            } else {
                stayTotal = calculateStayTotal(roomId, checkIn, checkOut, BigDecimal.valueOf(room.pricePerNight()));
            }
            double total = stayTotal.doubleValue() + tax;
            if (!Double.isFinite(total) || total < 0) throw new ValidationException("Importo prenotazione non valido.");
            String bookingSql = "INSERT INTO bookings (booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, tourist_tax, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note, status, source, checkin_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?, 'NOT_CHECKED_IN')";
            try (PreparedStatement booking = connection.prepareStatement(bookingSql)) {
                booking.setString(1, bookingCode); booking.setInt(2, roomId); booking.setString(3, room.roomCode());
                booking.setInt(4, guests); booking.setDate(5, Date.valueOf(checkIn)); booking.setDate(6, Date.valueOf(checkOut));
                booking.setInt(7, nights); booking.setDouble(8, total - tax > 0 && nights > 0 ? (total - tax) / nights : room.pricePerNight()); booking.setDouble(9, total);
                booking.setDouble(10, tax); booking.setString(11, firstName); booking.setString(12, lastName);
                booking.setString(13, phone); booking.setString(14, email); booking.setString(15, arrival);
                booking.setString(16, note); booking.setString(17, source); booking.executeUpdate();
            }
            int bookingId;
            try (PreparedStatement lookup = connection.prepareStatement("SELECT booking_id FROM bookings WHERE booking_code=?")) {
                lookup.setString(1, bookingCode);
                try (ResultSet result = lookup.executeQuery()) {
                    if (!result.next()) throw new SQLException("ID prenotazione OTA non restituito.");
                    bookingId = result.getInt(1);
                }
            }
            String sql = "INSERT INTO ota_blocks (room_id, source, external_ref, check_in, check_out) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                statement.setInt(1, roomId);
                statement.setString(2, source);
                statement.setString(3, ExternalReservationService.linkedExternalReference(bookingCode, externalRef));
                statement.setDate(4, Date.valueOf(checkIn));
                statement.setDate(5, Date.valueOf(checkOut));
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) throw new SQLException("ID blocco OTA non restituito dal database.");
                    int id = keys.getInt(1);
                    connection.commit();
                    return new ExternalReservationService.Block(id, roomId, checkIn, checkOut, source,
                        ExternalReservationService.linkedExternalReference(bookingCode, externalRef));
                }
            }
        } catch (SQLException | RuntimeException e) {
            try { connection.rollback(); } catch (SQLException rollbackError) { e.addSuppressed(rollbackError); }
            throw e;
        } finally {
            try { connection.setAutoCommit(originalAutoCommit); } catch (SQLException ignored) { }
        }
    }

    public boolean deleteOtaBlock(int id) throws SQLException {
        if (id < 1) throw new ValidationException("ID blocco OTA non valido.");
        return withRetry(() -> {
            boolean auto = connection.getAutoCommit(); connection.setAutoCommit(false);
            try {
                String code = null;
                try (PreparedStatement query = connection.prepareStatement("SELECT external_ref FROM ota_blocks WHERE id=?")) {
                    query.setInt(1, id); try (ResultSet rs = query.executeQuery()) {
                        if (!rs.next()) { connection.rollback(); return false; }
                        code = ExternalReservationService.linkedBookingCode(rs.getString(1));
                    }
                }
                if (code != null) try (PreparedStatement booking = connection.prepareStatement("DELETE FROM bookings WHERE booking_code=?")) {
                    booking.setString(1, code); booking.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement("DELETE FROM ota_blocks WHERE id=?")) {
                    statement.setInt(1, id); boolean deleted = statement.executeUpdate() > 0;
                    connection.commit(); if (deleted) ExternalReservationService.forgetCheckinStatus(id); return deleted;
                }
            } catch (SQLException | RuntimeException e) { connection.rollback(); throw e; }
            finally { connection.setAutoCommit(auto); }
        });
    }

    public List<BusyPeriod> findBusyPeriods(int roomId) throws SQLException {
        return withRetry(() -> {
            List<BusyPeriod> periods = new ArrayList<>();
            String bookingsSql = "SELECT booking_code, check_in_date, check_out_date, source FROM bookings WHERE room_id=? AND status<>'CANCELLED' ORDER BY check_in_date";
            try (PreparedStatement statement = connection.prepareStatement(bookingsSql)) {
                statement.setInt(1, roomId);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) periods.add(new BusyPeriod(roomId, rs.getDate(2).toLocalDate(),
                        rs.getDate(3).toLocalDate(), rs.getString(4), rs.getString(1)));
                }
            }
            String blocksSql = "SELECT source, external_ref, check_in, check_out FROM ota_blocks WHERE room_id=? AND (external_ref IS NULL OR external_ref NOT LIKE 'B:%') ORDER BY check_in";
            try (PreparedStatement statement = connection.prepareStatement(blocksSql)) {
                statement.setInt(1, roomId);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) periods.add(new BusyPeriod(roomId, rs.getDate(3).toLocalDate(),
                        rs.getDate(4).toLocalDate(), rs.getString(1), rs.getString(2)));
                }
            }
            periods.sort(java.util.Comparator.comparing(BusyPeriod::checkIn).thenComparing(BusyPeriod::checkOut));
            return periods;
        });
    }

    private void ensureNoOverlap(int roomId, LocalDate checkIn, LocalDate checkOut, String excludedBookingCode) throws SQLException {
        String bookingSql = "SELECT COUNT(*) FROM bookings WHERE room_id=? AND status<>'CANCELLED' AND check_in_date<? AND check_out_date>?"
            + (excludedBookingCode == null ? "" : " AND booking_code<>?");
        try (PreparedStatement statement = connection.prepareStatement(bookingSql)) {
            statement.setInt(1, roomId);
            statement.setDate(2, Date.valueOf(checkOut));
            statement.setDate(3, Date.valueOf(checkIn));
            if (excludedBookingCode != null) statement.setString(4, excludedBookingCode);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0)
                    throw new BookingConflictException("Le date si sovrappongono a una prenotazione attiva.");
            }
        }
        // Linked OTA blocks mirror a booking row. Active bookings are checked above; stale links
        // to cancelled or deleted bookings must never continue to reserve the room.
        String blocksSql = "SELECT COUNT(*) FROM ota_blocks WHERE room_id=? AND check_in<? AND check_out>? AND (external_ref IS NULL OR external_ref NOT LIKE 'B:%')";
        try (PreparedStatement statement = connection.prepareStatement(blocksSql)) {
            statement.setInt(1, roomId);
            statement.setDate(2, Date.valueOf(checkOut));
            statement.setDate(3, Date.valueOf(checkIn));
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0)
                    throw new BookingConflictException("Le date si sovrappongono a un blocco OTA/iCal esistente.");
            }
        }
        if (ExternalReservationService.overlaps(roomId, checkIn, checkOut))
            throw new BookingConflictException("Le date si sovrappongono a un blocco OTA/iCal esistente.");
    }

    public void saveBooking(Booking booking, boolean privacyAccepted) throws SQLException {
        withRetry(() -> { saveBookingOnce(booking, privacyAccepted); return null; });
    }

    private void saveBookingOnce(Booking booking, boolean privacyAccepted) throws SQLException {
        synchronized (ExternalReservationService.lock()) {
            saveBookingWithExternalBlocks(booking, privacyAccepted);
        }
    }

    private void saveBookingWithExternalBlocks(Booking booking, boolean privacyAccepted) throws SQLException {
        Room room = booking.roomId() > 0 ? findRoomById(booking.roomId()) : null;
        if (booking.roomId() > 0 && room == null) {
            throw new RoomNotFoundException("Camera non trovata nel database (ID: " + booking.roomId() + ").");
        }

        if (room != null && "maintenance".equalsIgnoreCase(room.status())) {
            throw new RoomUnavailableException("La camera selezionata è attualmente in manutenzione e non è prenotabile.");
        }

        // Validate booking data using BookingValidator
        BookingValidator.validateBooking(booking, room, privacyAccepted);

        long nights = ChronoUnit.DAYS.between(booking.checkInDate(), booking.checkOutDate());
        if (nights <= 0) {
            throw new ValidationException("La data di check-out deve essere successiva alla data di check-in.");
        }
        BigDecimal stayTotal;
        double pricePerNight;
        if (room != null && room.roomId() > 0) {
            stayTotal = calculateStayTotal(room.roomId(), booking.checkInDate(), booking.checkOutDate(),
                BigDecimal.valueOf(room.pricePerNight()));
            pricePerNight = nights > 0 ? stayTotal.divide(BigDecimal.valueOf(nights), 2, java.math.RoundingMode.HALF_UP).doubleValue() : 0;
        } else {
            stayTotal = BigDecimal.ZERO;
            pricePerNight = 0;
        }
        String source = booking.source() != null && !booking.source().isBlank() ? booking.source() : "DIRECT";
        double touristTax = isDirectSource(source)
            ? calculateDirectTouristTax(booking.guests(), nights)
            : booking.touristTax() == null ? 0 : booking.touristTax();
        validateTouristTax(touristTax);
        double totalPrice = stayTotal.doubleValue() + touristTax;

        boolean originalAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);

        try {
            if (booking.roomId() > 0) ensureNoOverlap(booking.roomId(), booking.checkInDate(), booking.checkOutDate(), null);

            // Insert booking with all NOT NULL columns
            String insertQuery = "INSERT INTO bookings (booking_code, room_id, room_value, guests, check_in_date, check_out_date, nights, price_per_night, total_price, tourist_tax, guest_nome, guest_cognome, guest_telefono, guest_email, orario_arrivo, note, status, source, checkin_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

            try (PreparedStatement insertStmt = connection.prepareStatement(insertQuery)) {
                String checkinStatus = booking.checkinStatus() != null && !booking.checkinStatus().isEmpty() ? booking.checkinStatus() : "NOT_CHECKED_IN";

                insertStmt.setString(1, booking.bookingCode());
                bindRoomId(insertStmt, 2, booking.roomId());
                insertStmt.setString(3, room == null ? null : room.roomCode());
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
                insertStmt.setString(18, source);
                insertStmt.setString(19, checkinStatus);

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
        return updateBooking(code, changes, false);
    }

    public boolean updateBooking(String code, Booking changes, boolean allowAdminOverride) throws SQLException {
        return updateBooking(code, changes, allowAdminOverride, allowAdminOverride);
    }

    public boolean updateBooking(String code, Booking changes, boolean allowAdminOverride, boolean allowPriceOverride) throws SQLException {
        return updateBooking(code, changes, allowAdminOverride, allowPriceOverride, false);
    }

    public boolean updateBooking(String code, Booking changes, boolean allowAdminOverride, boolean allowPriceOverride, boolean allowIncompleteGuest) throws SQLException {
        synchronized (ExternalReservationService.lock()) {
            return withRetry(() -> updateBookingOnce(code, changes, allowAdminOverride, allowPriceOverride, allowIncompleteGuest));
        }
    }

    private boolean updateBookingOnce(String code, Booking changes, boolean allowAdminOverride, boolean allowPriceOverride, boolean allowIncompleteGuest) throws SQLException {
        Booking existing = findBookingByCode(code);
        if (existing == null) return false;
        int roomId = changes.roomId() >= 0 ? changes.roomId() : existing.roomId();
        boolean assignedRoom = roomId > 0;
        Room room = assignedRoom ? findRoomById(roomId) : null;
        if (assignedRoom && room == null) throw new RoomNotFoundException("Camera non trovata.");
        if (room != null && "maintenance".equalsIgnoreCase(room.status())) throw new RoomUnavailableException("La camera è in manutenzione.");
        int guests = changes.guests();
        if (guests < 1 || guests > 20) throw new ValidationException("Il numero di ospiti deve essere compreso tra 1 e 20.");
        if (assignedRoom) BookingValidator.validateGuestCapacity(guests, room, allowAdminOverride);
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
        String source = changes.source() != null && !changes.source().isEmpty() ? changes.source() : existing.source();
        if (source == null || source.isEmpty()) source = "DIRECT";
        if (!java.util.Set.of("DIRECT", "SITO", "BOOKING", "BOOKING.COM", "AIRBNB", "ICAL", "EMAIL", "TELEFONO", "PHONE", "MANUAL").contains(source.toUpperCase(java.util.Locale.ROOT)))
            throw new ValidationException("Canale prenotazione non riconosciuto: " + source);
        long nights = ChronoUnit.DAYS.between(in, out);
        double requestedPrice = changes.pricePerNight();
        if (!Double.isFinite(requestedPrice) || requestedPrice < 0 || (requestedPrice == 0 && assignedRoom && !allowPriceOverride))
            throw new ValidationException("Il prezzo stanza deve essere un importo valido e maggiore di zero, salvo mantenimento del prezzo attuale; i valori negativi non sono consentiti.");
        // Calculate expected total from daily_rates (source of truth)
        BigDecimal expectedStayTotal;
        if (assignedRoom && room != null && room.roomId() > 0) {
            expectedStayTotal = calculateStayTotal(roomId, in, out, BigDecimal.valueOf(room.pricePerNight()));
        } else {
            expectedStayTotal = BigDecimal.valueOf(requestedPrice * nights);
        }
        // Allow planner date-only edits (requestedPrice == 0) or prices matching daily rates
        boolean retainingExistingPrice = Math.abs(requestedPrice - existing.pricePerNight()) <= 0.005;
        if (assignedRoom && !allowAdminOverride && !allowPriceOverride && !retainingExistingPrice
                && requestedPrice > 0 && Math.abs(requestedPrice * nights - expectedStayTotal.doubleValue()) > 0.01)
            throw new ValidationException(String.format(java.util.Locale.ROOT,
                "Il prezzo totale indicato (€%.2f) differisce dal totale basato sulle tariffe giornaliere (€%.2f).",
                requestedPrice * nights, expectedStayTotal.doubleValue()));
        // Derive price_per_night from daily rates when no explicit override
        double effectivePricePerNight = requestedPrice > 0 ? requestedPrice
            : expectedStayTotal.divide(BigDecimal.valueOf(nights), 2, java.math.RoundingMode.HALF_UP).doubleValue();
        double expectedTax = isDirectSource(source) ? calculateDirectTouristTax(guests, (long) nights) : 0;
        double touristTax = isDirectSource(source)
            ? changes.touristTax() != null ? changes.touristTax() : expectedTax
            : changes.touristTax() != null ? changes.touristTax() : (existing.touristTax() == null ? 0 : existing.touristTax());
        validateTouristTax(touristTax);
        if (!allowAdminOverride && isDirectSource(source) && Math.abs(touristTax - expectedTax) > 0.005)
            throw new ValidationException(String.format(java.util.Locale.ROOT,
                "La tassa di soggiorno (€%.2f) non coincide con il calcolo previsto (€%.2f).", touristTax, expectedTax));
        String requestedGuestNome = changes.guestNome() == null ? null : changes.guestNome().trim();
        String requestedGuestCognome = changes.guestCognome() == null ? null : changes.guestCognome().trim();
        String guestNome = requestedGuestNome == null || requestedGuestNome.isEmpty() ? existing.guestNome() : requestedGuestNome;
        String guestCognome = requestedGuestCognome == null || requestedGuestCognome.isEmpty() ? existing.guestCognome() : requestedGuestCognome;
        if (!allowIncompleteGuest && (guestNome == null || guestNome.isBlank() || guestCognome == null || guestCognome.isBlank()))
            throw new ValidationException("Nome e cognome dell'ospite sono obbligatori.");
        boolean auto = connection.getAutoCommit(); connection.setAutoCommit(false);
        try {
            if (assignedRoom && !"CANCELLED".equals(status)) ensureNoOverlap(roomId, in, out, code);
            String checkinStatus = changes.checkinStatus() != null && !changes.checkinStatus().isEmpty() ? changes.checkinStatus() : existing.checkinStatus();
            if (checkinStatus == null || checkinStatus.isEmpty()) checkinStatus = "NOT_CHECKED_IN";

            String sql = "UPDATE bookings SET room_id=?, room_value=?, guests=?, check_in_date=?, check_out_date=?, nights=?, price_per_night=?, tourist_tax=?, total_price=?, guest_nome=?, guest_cognome=?, guest_telefono=?, guest_email=?, orario_arrivo=?, note=?, status=?, source=?, checkin_status=? WHERE booking_code=?";
            try (PreparedStatement p=connection.prepareStatement(sql)) {
                bindRoomId(p, 1, roomId);
                p.setString(2, room == null ? null : room.roomCode());
                p.setInt(3, guests);
                p.setDate(4, Date.valueOf(in));
                p.setDate(5, Date.valueOf(out));
                p.setLong(6, (long) nights);
                p.setDouble(7, effectivePricePerNight);
                p.setDouble(8, touristTax);
                p.setDouble(9, effectivePricePerNight * nights + touristTax);
                p.setString(10, guestNome);
                p.setString(11, guestCognome);
                p.setString(12, changes.guestTelefono() != null ? changes.guestTelefono().trim() : existing.guestTelefono());
                p.setString(13, changes.guestEmail() != null ? changes.guestEmail().trim() : existing.guestEmail());
                p.setString(14, changes.orarioArrivo() != null ? changes.orarioArrivo() : existing.orarioArrivo());
                p.setString(15, changes.note() != null ? changes.note() : existing.note());
                p.setString(16, status);
                p.setString(17, source);
                p.setString(18, checkinStatus);
                p.setString(19, code);
                boolean found=p.executeUpdate()>0;
                if (found && "CANCELLED".equals(status)) deleteLinkedOtaBlocks(code);
                connection.commit();
                if (found && "CANCELLED".equals(status)) ExternalReservationService.deleteBlocksForBookingCode(code);
                return found;
            }
        } catch (SQLException | RuntimeException e) { connection.rollback(); throw e; }
        finally { connection.setAutoCommit(auto); }
    }

    static void bindRoomId(PreparedStatement statement, int parameterIndex, int roomId) throws SQLException {
        if (roomId > 0) statement.setInt(parameterIndex, roomId);
        else statement.setNull(parameterIndex, java.sql.Types.INTEGER);
    }

    public boolean updateStatus(String code, String status) throws SQLException {
        String normalized = validStatus(status);
        synchronized (ExternalReservationService.lock()) {
          return withRetry(() -> {
            Booking current = findBookingByCode(code);
            if (current == null) return false;
            if ("CANCELLED".equalsIgnoreCase(current.status()) && !"CANCELLED".equals(normalized) && current.roomId() > 0) {
                Room room = findRoomById(current.roomId());
                if (room == null) throw new RoomNotFoundException("Camera non trovata.");
                if ("maintenance".equalsIgnoreCase(room.status())) throw new RoomUnavailableException("La camera è in manutenzione.");
                BookingValidator.validateGuestCapacity(current.guests(), room);
                ensureNoOverlap(current.roomId(), current.checkInDate(), current.checkOutDate(), code);
            }
            if ("CONFIRMED".equals(normalized)) {
                String currentStatus = current.status() == null ? "PENDING" : current.status().toUpperCase(java.util.Locale.ROOT);
                if (!"PAYMENT_PENDING".equals(currentStatus) && !"CONFIRMED".equals(currentStatus)) {
                    throw new ValidationException("Genera prima il link di pagamento prima di confermare la prenotazione come pagata.");
                }
            }
            return updateStatusOnce(code, normalized);
          });
        }
    }

    public boolean updateCheckinStatus(String code, String checkinStatus) throws SQLException {
        String normalized = CheckinService.normalizeStatus(checkinStatus);
        return withRetry(() -> {
            try (PreparedStatement p = connection.prepareStatement(
                    "UPDATE bookings SET checkin_status=? WHERE booking_code=?")) {
                p.setString(1, normalized);
                p.setString(2, code);
                return p.executeUpdate() > 0;
            }
        });
    }

    public List<BookingGuest> findBookingGuests(String bookingCode) throws SQLException {
        return withRetry(() -> {
            List<BookingGuest> guests = new ArrayList<>();
            String sql = "SELECT g.guest_id,g.booking_id,g.tipo_alloggiato,g.cognome,g.nome,g.sesso,g.data_nascita,g.comune_nascita,g.provincia_nascita,g.stato_nascita,g.cittadinanza,g.tipo_documento,g.numero_documento,g.luogo_rilascio_documento FROM booking_guests g JOIN bookings b ON b.booking_id=g.booking_id WHERE b.booking_code=? ORDER BY g.guest_id";
            try (PreparedStatement p=connection.prepareStatement(sql)) {
                p.setString(1, bookingCode); try (ResultSet rs=p.executeQuery()) {
                    while (rs.next()) guests.add(readGuest(rs));
                }
            }
            return guests;
        });
    }

    public boolean replaceBookingGuests(String bookingCode, List<BookingGuest> guests) throws SQLException {
        if (guests == null || guests.isEmpty() || guests.size() > 20) throw new ValidationException("Il numero di ospiti deve essere compreso tra 1 e 20.");
        if (guests.size() == 1 && !"16".equals(guests.get(0).tipoAlloggiato()))
            throw new ValidationException("Con un solo ospite il tipo alloggiato deve essere 16 — Ospite singolo.");
        if (guests.size() > 1) {
            String head = guests.get(0).tipoAlloggiato();
            String member = "17".equals(head) ? "19" : "18".equals(head) ? "20" : null;
            if (member == null || guests.stream().skip(1).anyMatch(guest -> !member.equals(guest.tipoAlloggiato())))
                throw new ValidationException("Per più ospiti seleziona Capofamiglia con Membri della famiglia oppure Capogruppo con Membri del gruppo.");
        }
        return withRetry(() -> {
            boolean auto=connection.getAutoCommit(); connection.setAutoCommit(false);
            try {
                int bookingId; long nights; double pricePerNight; double touristTax; double totalPrice; String source;
                try (PreparedStatement p=connection.prepareStatement("SELECT booking_id,nights,price_per_night,tourist_tax,total_price,source FROM bookings WHERE booking_code=?")) {
                    p.setString(1,bookingCode); try(ResultSet rs=p.executeQuery()) {
                        if(!rs.next()) { connection.rollback(); return false; }
                        bookingId=rs.getInt(1);
                        nights=rs.getLong(2); pricePerNight=rs.getDouble(3); touristTax=rs.getDouble(4);
                        totalPrice=rs.getDouble(5); source=rs.getString(6);
                    }
                }
                double updatedTax=touristTax;
                double updatedTotal=totalPrice;
                // Direct bookings calculate tax per guest and night. A zero room rate is
                // used for imported/unpriced stays; preserve their stored amounts exactly.
                if (isDirectSource(source) && pricePerNight != 0 && nights > 0) {
                    updatedTax=calculateDirectTouristTax(guests.size(),nights);
                    updatedTotal=nights*pricePerNight+updatedTax;
                }
                try (PreparedStatement p=connection.prepareStatement("UPDATE bookings SET guests=?,tourist_tax=?,total_price=? WHERE booking_id=?")) {
                    p.setInt(1, guests.size()); p.setDouble(2,updatedTax); p.setDouble(3,updatedTotal); p.setInt(4, bookingId); p.executeUpdate();
                }
                try(PreparedStatement p=connection.prepareStatement("DELETE FROM booking_guests WHERE booking_id=?")) { p.setInt(1,bookingId); p.executeUpdate(); }
                String sql="INSERT INTO booking_guests (booking_id,tipo_alloggiato,cognome,nome,sesso,data_nascita,comune_nascita,provincia_nascita,stato_nascita,cittadinanza,tipo_documento,numero_documento,luogo_rilascio_documento) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)";
                try(PreparedStatement p=connection.prepareStatement(sql)) {
                    for(BookingGuest g:guests) {
                        validateGuest(g);
                        p.setInt(1,bookingId); p.setString(2,g.tipoAlloggiato()); p.setString(3,g.cognome().trim());
                        p.setString(4,g.nome().trim()); p.setString(5,g.sesso());
                        if(g.dataNascita()==null) p.setNull(6,Types.DATE); else p.setDate(6,Date.valueOf(g.dataNascita()));
                        p.setString(7,blank(g.comuneNascita())); p.setString(8,blank(g.provinciaNascita()));
                        p.setString(9,blank(g.statoNascita())); p.setString(10,blank(g.cittadinanza()));
                        p.setString(11,blank(g.tipoDocumento())); p.setString(12,blank(g.numeroDocumento()));
                        p.setString(13,blank(g.luogoRilascioDocumento())); p.addBatch();
                    }
                    p.executeBatch();
                }
                connection.commit(); return true;
            } catch(SQLException | RuntimeException e) { connection.rollback(); throw e; }
            finally { connection.setAutoCommit(auto); }
        });
    }

    public List<AlloggiatiExportService.Record> findAlloggiatiRecords(LocalDate arrival) throws SQLException {
        return withRetry(() -> {
            List<AlloggiatiExportService.Record> rows=new ArrayList<>();
            String sql="SELECT b.check_in_date,b.nights,g.guest_id,g.booking_id,g.tipo_alloggiato,g.cognome,g.nome,g.sesso,g.data_nascita,g.comune_nascita,g.provincia_nascita,g.stato_nascita,g.cittadinanza,g.tipo_documento,g.numero_documento,g.luogo_rilascio_documento FROM bookings b JOIN booking_guests g ON g.booking_id=b.booking_id WHERE b.check_in_date=? AND b.status<>'CANCELLED' ORDER BY b.booking_id,g.guest_id";
            try(PreparedStatement p=connection.prepareStatement(sql)) {
                p.setDate(1,Date.valueOf(arrival)); try(ResultSet rs=p.executeQuery()) {
                    while(rs.next()) rows.add(new AlloggiatiExportService.Record(readGuest(rs),rs.getDate("check_in_date").toLocalDate(),rs.getInt("nights")));
                }
            }
            return rows;
        });
    }

    private static BookingGuest readGuest(ResultSet rs) throws SQLException {
        Date birth=rs.getDate("data_nascita");
        return new BookingGuest(rs.getInt("guest_id"),rs.getInt("booking_id"),rs.getString("tipo_alloggiato"),
            rs.getString("cognome"),rs.getString("nome"),rs.getString("sesso"),birth==null?null:birth.toLocalDate(),
            rs.getString("comune_nascita"),rs.getString("provincia_nascita"),rs.getString("stato_nascita"),
            rs.getString("cittadinanza"),rs.getString("tipo_documento"),rs.getString("numero_documento"),rs.getString("luogo_rilascio_documento"));
    }
    private static String blank(String value) { return value==null?"":value.trim(); }
    private static void validateGuest(BookingGuest g) {
        if(g==null || g.tipoAlloggiato()==null || g.tipoAlloggiato().length()>2 || blank(g.cognome()).isEmpty() || blank(g.nome()).isEmpty()
            || blank(g.cognome()).length()>50 || blank(g.nome()).length()>30 || !List.of("1","2").contains(g.sesso()))
            throw new ValidationException("Dati ospite non validi.");
        int[] lengths={9,2,9,9,5,20,9};
        String[] values={g.comuneNascita(),g.provinciaNascita(),g.statoNascita(),g.cittadinanza(),g.tipoDocumento(),g.numeroDocumento(),g.luogoRilascioDocumento()};
        for(int i=0;i<values.length;i++) if(blank(values[i]).length()>lengths[i]) throw new ValidationException("Un campo ospite supera la lunghezza prevista per Alloggiati Web.");
    }
    private boolean updateStatusOnce(String code, String status) throws SQLException {
        String normalized=validStatus(status);
        boolean auto=connection.getAutoCommit(); connection.setAutoCommit(false);
        try (PreparedStatement p=connection.prepareStatement("UPDATE bookings SET status=? WHERE booking_code=?")) {
            p.setString(1,normalized); p.setString(2,code);
            boolean updated=p.executeUpdate()>0;
            if (updated && "CANCELLED".equals(normalized)) deleteLinkedOtaBlocks(code);
            connection.commit();
            if (updated && "CANCELLED".equals(normalized)) ExternalReservationService.deleteBlocksForBookingCode(code);
            return updated;
        } catch(SQLException | RuntimeException e) { connection.rollback(); throw e; }
        finally { connection.setAutoCommit(auto); }
    }

    private void deleteLinkedOtaBlocks(String code) throws SQLException {
        try (PreparedStatement blocks=connection.prepareStatement("DELETE FROM ota_blocks WHERE external_ref LIKE ?")) {
            blocks.setString(1, "B:" + code + "|%");
            blocks.executeUpdate();
        }
    }
    public boolean deleteBooking(String code) throws SQLException {
        return withRetry(() -> deleteBookingOnce(code));
    }
    private boolean deleteBookingOnce(String code) throws SQLException {
        boolean auto = connection.getAutoCommit(); connection.setAutoCommit(false);
        try {
            deleteLinkedOtaBlocks(code);
            try (PreparedStatement p=connection.prepareStatement("DELETE FROM bookings WHERE booking_code=?")) {
                p.setString(1,code); boolean deleted = p.executeUpdate()>0; connection.commit();
                if (deleted) ExternalReservationService.deleteBlocksForBookingCode(code);
                return deleted;
            }
        } catch (SQLException | RuntimeException e) { connection.rollback(); throw e; }
        finally { connection.setAutoCommit(auto); }
    }

    private static String clean(String value, String fallback, int max) {
        String result = value == null || value.isBlank() ? fallback : value.trim();
        if (result.length() > max) throw new ValidationException("Un campo ospite supera la lunghezza consentita.");
        return result;
    }

    private static String generateBookingCode() {
        String alphabet = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        java.security.SecureRandom random = new java.security.SecureRandom();
        StringBuilder code = new StringBuilder("BK-");
        for (int i=0; i<6; i++) code.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return code.toString();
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

    static double calculateDirectTouristTax(int guests, long nights) {
        if (guests < 1 || nights < 1) throw new ValidationException("Ospiti e notti devono essere maggiori di zero per calcolare la tassa di soggiorno.");
        return DIRECT_TOURIST_TAX_PER_GUEST_PER_NIGHT
            .multiply(BigDecimal.valueOf(guests))
            .multiply(BigDecimal.valueOf(nights))
            .setScale(2)
            .doubleValue();
    }

    private static boolean isDirectSource(String source) {
        String normalized = source == null ? "" : source.trim();
        return normalized.isEmpty() || "DIRECT".equalsIgnoreCase(normalized) || "SITO".equalsIgnoreCase(normalized);
    }

    /**
     * Sum of daily_rates.price for each date in [checkIn, checkOut).
     * Falls back to fallbackPrice when no row exists for a date.
     */
    private BigDecimal calculateStayTotal(int roomId, LocalDate checkIn, LocalDate checkOut, BigDecimal fallbackPrice)
            throws SQLException {
        if (checkOut.isBefore(checkIn) || checkIn.equals(checkOut)) {
            return BigDecimal.ZERO;
        }
        BigDecimal total = BigDecimal.ZERO;
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        java.sql.Date[] dates = new java.sql.Date[(int) nights];
        for (long d = 0; d < nights; d++) {
            dates[(int) d] = java.sql.Date.valueOf(checkIn.plusDays(d));
        }
        // Batch query for rates within the stay window
        try {
            StringBuilder sb = new StringBuilder("SELECT rate_date, price FROM daily_rates WHERE room_id=? AND rate_date IN (");
            for (int i = 0; i < nights; i++) {
                if (i > 0) sb.append(",");
                sb.append("?");
            }
            sb.append(") ORDER BY rate_date");
            try (PreparedStatement ps = connection.prepareStatement(sb.toString())) {
                ps.setInt(1, roomId);
                for (int i = 0; i < nights; i++) {
                    ps.setObject(2 + i, dates[i]);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    java.util.Map<java.sql.Date, BigDecimal> map = new java.util.LinkedHashMap<>();
                    while (rs.next()) {
                        map.put(rs.getDate("rate_date"), rs.getBigDecimal("price"));
                    }
                    for (long d = 0; d < nights; d++) {
                        BigDecimal p = map.get(dates[(int) d]);
                        total = total.add(p != null ? p : fallbackPrice);
                    }
                    return total;
                }
            }
        } catch (SQLException e) {
            // Batch failed; fall back to per-date loop
        }
        for (long d = 0; d < nights; d++) {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT price FROM daily_rates WHERE room_id=? AND rate_date=?")) {
                ps.setInt(1, roomId);
                ps.setObject(2, dates[(int) d]);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        total = total.add(rs.getBigDecimal("price"));
                    } else {
                        total = total.add(fallbackPrice);
                    }
                }
            }
        }
        return total;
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
