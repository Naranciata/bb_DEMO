package com.bbdemo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;

/** HTTP endpoints for the simulated OTA and check-in flows. */
public class OperationsHttpHandler implements HttpHandler {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final boolean ota;
    private final BookingListing bookingListing;
    private final OtaBlockListing otaBlockListing;
    private final StatusUpdater statusUpdater;
    private final BlockDeleter blockDeleter;

    @FunctionalInterface interface BookingListing { List<Booking> find() throws SQLException; }
    @FunctionalInterface interface OtaBlockListing { List<ExternalReservationService.Block> find() throws SQLException; }
    @FunctionalInterface interface StatusUpdater { boolean update(String code, String status) throws SQLException; }
    @FunctionalInterface interface BlockDeleter { boolean delete(int id) throws SQLException; }

    public OperationsHttpHandler(boolean ota) {
        this(ota, OperationsHttpHandler::readBookingsFromDatabase, OperationsHttpHandler::readOtaBlocksFromDatabase,
            OperationsHttpHandler::updateStatusInDatabase, OperationsHttpHandler::deleteOtaBlockFromDatabase);
    }

    OperationsHttpHandler(boolean ota, BookingListing bookingListing) {
        this(ota, bookingListing, OperationsHttpHandler::readOtaBlocksFromDatabase,
            OperationsHttpHandler::updateStatusInDatabase, OperationsHttpHandler::deleteOtaBlockFromDatabase);
    }

    OperationsHttpHandler(boolean ota, BookingListing bookingListing, OtaBlockListing otaBlockListing,
                          StatusUpdater statusUpdater) {
        this(ota, bookingListing, otaBlockListing, statusUpdater, OperationsHttpHandler::deleteOtaBlockFromDatabase);
    }

    OperationsHttpHandler(boolean ota, BookingListing bookingListing, OtaBlockListing otaBlockListing,
                          StatusUpdater statusUpdater, BlockDeleter blockDeleter) {
        this.ota = ota;
        this.bookingListing = bookingListing;
        this.otaBlockListing = otaBlockListing;
        this.statusUpdater = statusUpdater;
        this.blockDeleter = blockDeleter;
    }

    @Override public void handle(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) { exchange.sendResponseHeaders(204, -1); return; }
        try {
            String method = exchange.getRequestMethod().toUpperCase();
            String[] parts = exchange.getRequestURI().getPath().split("/");
            if (!ota && method.equals("GET") && parts.length == 4 && "export-txt".equals(parts[3])) {
                String dateText = queryParameter(exchange.getRequestURI().getRawQuery(), "date");
                LocalDate date;
                try { date = LocalDate.parse(dateText); }
                catch (Exception e) { throw new ValidationException("Il parametro date deve essere YYYY-MM-DD."); }
                byte[] file;
                try (Connection c=DatabaseConfig.getConnection()) {
                    file=AlloggiatiExportService.formatFile(new BookingRepository(c).findAlloggiatiRecords(date));
                }
                exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=ISO-8859-1");
                exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"alloggiati_"+date+".txt\"");
                exchange.sendResponseHeaders(200,file.length);
                try(var out=exchange.getResponseBody()) { out.write(file); }
                return;
            }
            if (ota && method.equals("GET") && parts.length == 3) {
                List<Map<String, Object>> entries = otaPayload(bookingListing.find(), otaBlockListing.find());
                send(exchange, 200, JSON.writeValueAsString(entries));
                return;
            }
            if (ota && method.equals("POST") && parts.length == 4 && parts[3].equals("import")) {
                JsonNode body = body(exchange);
                int roomId = requiredInt(body, "roomId", "room_id");
                LocalDate in = requiredDate(body, "checkInDate", "check_in_date", "checkIn");
                LocalDate out = requiredDate(body, "checkOutDate", "check_out_date", "checkOut");
                String source = text(body, "source");
                String id = text(body, "externalId", "external_id");
                if ("OUT_OF_ORDER".equalsIgnoreCase(source)) {
                    try (Connection c = DatabaseConfig.getConnection()) {
                        ExternalReservationService.Block block = new BookingRepository(c).createOutOfOrderBlock(roomId, in, out, id);
                        send(exchange, 201, JSON.writeValueAsString(otaBlockPayload(block)));
                    }
                    return;
                }
                OtaBookingImport details = new OtaBookingImport(integer(body,1,"guests"),
                    text(body,"guestNome","guest_nome","name","firstName"), text(body,"guestCognome","guest_cognome","surname","lastName"),
                    text(body,"guestTelefono","guest_telefono","phone"), text(body,"guestEmail","guest_email","email"),
                    text(body,"orarioArrivo","orario_arrivo","arrivalTime"), text(body,"note"), decimal(body,0,"touristTax","tourist_tax"),
                    decimalNullable(body,"totalPrice","total_price"));
                try (Connection c = DatabaseConfig.getConnection()) {
                    BookingRepository repository = new BookingRepository(c);
                    Room room = repository.findRoomById(roomId);
                    if (room == null) throw new RoomNotFoundException("Camera non trovata.");
                    ExternalReservationService.Block block = repository.importOtaBooking(roomId, in, out, source, id, details);
                    send(exchange, 201, JSON.writeValueAsString(otaBlockPayload(block)));
                }
                return;
            }
            if (ota && method.equals("DELETE") && parts.length == 4) {
                int id;
                try { id = Integer.parseInt(parts[3]); }
                catch (NumberFormatException e) { throw new ValidationException("ID blocco OTA non valido."); }
                if (!blockDeleter.delete(id)) throw new RoomNotFoundException("Blocco OTA non trovato.");
                ExternalReservationService.forgetCheckinStatus(id);
                send(exchange, 200, JSON.writeValueAsString(java.util.Map.of("deleted", true, "id", id)));
                return;
            }
            if (!ota && method.equals("POST") && parts.length == 5 && parts[4].equals("export")) {
                try (Connection c = DatabaseConfig.getConnection()) {
                    BookingRepository repository = new BookingRepository(c);
                    Integer otaBlockId = syntheticOtaBlockId(parts[3]);
                    Booking booking;
                    if (otaBlockId != null) {
                        ExternalReservationService.Block block = repository.findOtaBlockById(otaBlockId);
                        booking = block == null ? null : bookingForOtaBlock(block);
                    } else {
                        booking = repository.findBookingByCode(parts[3]);
                    }
                    if (booking == null) throw new RoomNotFoundException("Prenotazione non trovata.");
                    send(exchange, 200, JSON.writeValueAsString(java.util.Map.of(
                        "simulation", true, "format", "ALLOGGIATI_WEB_PREVIEW",
                        "preview", CheckinService.alloggiatiPreview(booking))));
                }
                return;
            }
            if (!ota && method.equals("POST") && parts.length == 5 && parts[4].equals("status")) {
                JsonNode body = body(exchange);
                String status = text(body, "checkinStatus", "checkin_status", "status");
                Integer otaBlockId = syntheticOtaBlockId(parts[3]);
                if (otaBlockId != null) {
                    try (Connection c = DatabaseConfig.getConnection()) {
                        if (new BookingRepository(c).findOtaBlockById(otaBlockId) == null)
                            throw new RoomNotFoundException("Blocco OTA non trovato.");
                    }
                    ExternalReservationService.updateCheckinStatus(otaBlockId, status);
                } else if (!statusUpdater.update(parts[3], status)) {
                    throw new RoomNotFoundException("Prenotazione non trovata.");
                }
                send(exchange, 200, JSON.writeValueAsString(checkinStatusPayload(parts[3], status)));
                return;
            }
            error(exchange, 405, "Metodo o percorso non consentito.");
        } catch (ValidationException e) { error(exchange, 400, e.getMessage()); }
        catch (BookingConflictException e) { error(exchange, 409, e.getMessage()); }
        catch (RoomNotFoundException e) { error(exchange, 404, e.getMessage()); }
        catch (Exception e) { error(exchange, 500, "Errore interno del server."); }
    }

    private static JsonNode body(HttpExchange exchange) throws IOException {
        try { JsonNode node = JSON.readTree(exchange.getRequestBody());
            if (node == null || !node.isObject()) throw new ValidationException("Il corpo deve essere un oggetto JSON.");
            return node;
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new ValidationException("JSON non valido."); }
    }

    private static List<Booking> readBookingsFromDatabase() throws SQLException {
        try (Connection c = DatabaseConfig.getConnection()) {
            return new BookingRepository(c).findAllBookings();
        }
    }

    private static List<ExternalReservationService.Block> readOtaBlocksFromDatabase() throws SQLException {
        try (Connection c = DatabaseConfig.getConnection()) {
            return new BookingRepository(c).findAllOtaBlocks();
        }
    }

    private static boolean updateStatusInDatabase(String code, String status) throws SQLException {
        try (Connection c = DatabaseConfig.getConnection()) {
            return new BookingRepository(c).updateCheckinStatus(code, status);
        }
    }

    private static boolean deleteOtaBlockFromDatabase(int id) throws SQLException {
        try (Connection c = DatabaseConfig.getConnection()) {
            return new BookingRepository(c).deleteOtaBlock(id);
        }
    }
    private static String text(JsonNode node, String... names) {
        for (String name : names) if (node.hasNonNull(name) && node.get(name).isValueNode()) return node.get(name).asText();
        return null;
    }

    static Map<String, Object> checkinStatusPayload(String bookingCode, String status) {
        return Map.of("bookingCode", bookingCode, "checkinStatus", CheckinService.normalizeStatus(status));
    }

    static Map<String, Object> otaBlockPayload(ExternalReservationService.Block block) {
        return Map.of(
            "id", block.id(),
            "roomId", block.roomId(),
            "checkIn", block.checkIn().toString(),
            "checkOut", block.checkOut().toString(),
            "source", block.source(),
            "checkinStatus", ExternalReservationService.checkinStatus(block.id()),
            "externalId", ExternalReservationService.displayExternalReference(block.externalId()) == null ? "" : ExternalReservationService.displayExternalReference(block.externalId())
        );
    }

    static List<Map<String, Object>> otaPayload(List<Booking> bookings, List<ExternalReservationService.Block> blocks) {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (Booking booking : bookings) {
            String source = booking.source() == null ? "" : booking.source().toUpperCase(java.util.Locale.ROOT);
            if (("BOOKING".equals(source) || "AIRBNB".equals(source) || "ICAL".equals(source))
                    && !"CANCELLED".equalsIgnoreCase(booking.status())) {
                entries.add(Map.of(
                    "id", 0,
                    "roomId", booking.roomId(),
                    "checkIn", booking.checkInDate() == null ? "" : booking.checkInDate().toString(),
                    "checkOut", booking.checkOutDate() == null ? "" : booking.checkOutDate().toString(),
                    "source", "ICAL".equals(source) ? "AIRBNB" : source,
                    "checkinStatus", booking.checkinStatus() == null ? "NOT_CHECKED_IN" : booking.checkinStatus(),
                    "externalId", booking.bookingCode() == null ? "" : booking.bookingCode()
                ));
            }
        }
        for (ExternalReservationService.Block block : blocks) {
            if (ExternalReservationService.linkedBookingCode(block.externalId()) != null) continue;
            entries.add(otaBlockPayload(block));
        }
        return entries;
    }

    static Integer syntheticOtaBlockId(String code) {
        if (code == null || !code.startsWith("OTA-")) return null;
        try {
            int id = Integer.parseInt(code.substring(4));
            if (id > 0) return id;
        } catch (NumberFormatException ignored) { }
        throw new ValidationException("Codice blocco OTA non valido.");
    }

    static Booking bookingForOtaBlock(ExternalReservationService.Block block) {
        String guestReference = block.externalId() == null || block.externalId().isBlank()
            ? "Ospite OTA" : block.externalId();
        int nights = (int) java.time.temporal.ChronoUnit.DAYS.between(block.checkIn(), block.checkOut());
        return new Booking(0, "OTA-" + block.id(), block.roomId(), "Camera " + block.roomId(), 1,
            block.checkIn(), block.checkOut(), nights, 0, 0, guestReference, "", "", "", "", "",
            "CONFIRMED", null, 0.0, block.source(), ExternalReservationService.checkinStatus(block.id()));
    }
    private static int requiredInt(JsonNode node, String... names) {
        try { return Integer.parseInt(text(node, names)); }
        catch (Exception e) { throw new ValidationException("roomId non valido."); }
    }
    private static LocalDate requiredDate(JsonNode node, String... names) {
        try { return LocalDate.parse(text(node, names)); }
        catch (Exception e) { throw new ValidationException("Date non valide."); }
    }
    private static int integer(JsonNode n,int fallback,String...keys) { try { String v=text(n,keys); return v==null?fallback:Integer.parseInt(v); } catch(Exception e) { throw new ValidationException("Numero ospiti non valido."); } }
    private static Double decimal(JsonNode n,double fallback,String...keys) { Double value=decimalNullable(n,keys); return value==null?fallback:value; }
    private static Double decimalNullable(JsonNode n,String...keys) { try { String v=text(n,keys); return v==null||v.isBlank()?null:Double.valueOf(v); } catch(Exception e) { throw new ValidationException("Importo non valido."); } }
    private static String queryParameter(String query,String wanted) {
        if(query==null) return null;
        for(String pair:query.split("&")) { String[] parts=pair.split("=",2); if(parts.length==2 && wanted.equals(java.net.URLDecoder.decode(parts[0],StandardCharsets.UTF_8))) return java.net.URLDecoder.decode(parts[1],StandardCharsets.UTF_8); }
        return null;
    }
    private static void send(HttpExchange exchange, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(code, bytes.length);
        try (var out = exchange.getResponseBody()) { out.write(bytes); }
    }
    private static void error(HttpExchange exchange, int code, String message) throws IOException {
        send(exchange, code, JSON.writeValueAsString(java.util.Map.of("error", message == null ? "Richiesta non valida." : message)));
    }
}
