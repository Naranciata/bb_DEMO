package com.bbdemo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class BookingsHttpHandler implements HttpHandler {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper()
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private final PaymentLinkService paymentLinkService;

    public BookingsHttpHandler() { this(PaymentLinkServiceFactory.fromEnvironment()); }

    BookingsHttpHandler(PaymentLinkService paymentLinkService) { this.paymentLinkService = paymentLinkService; }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        String method = exchange.getRequestMethod();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String path = exchange.getRequestURI().getPath();
        String[] pathParts = path.split("/");
        boolean itemPath = pathParts.length >= 4 && !pathParts[3].isBlank();
        boolean supported = isSupportedBookingRequest(method, itemPath, pathParts);
        if (!supported) {
            sendError(exchange, 405, "Metodo non consentito");
            return;
        }

        JsonNode requestJson = null;
        if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method)) {
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) body.append(line);
            }
            if (body.toString().trim().isEmpty()) {
                sendError(exchange, 400, "Il corpo della richiesta JSON è vuoto.");
                return;
            }
            try {
                requestJson = parseRequestJson(body.toString());
            } catch (ValidationException e) {
                sendError(exchange, 400, e.getMessage());
                return;
            }
        }

        try (Connection connection = DatabaseConfig.getConnection()) {
            BookingRepository repository = new BookingRepository(connection);
            String jsonResponse;
            int statusCode = 200;

            if ("GET".equalsIgnoreCase(method)) {
                if (itemPath && pathParts.length == 5 && "guests".equals(pathParts[4])) {
                    if (repository.findBookingByCode(pathParts[3]) == null) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                    jsonResponse = JSON_MAPPER.writeValueAsString(guestPayload(repository.findBookingGuests(pathParts[3])));
                } else {
                    List<Booking> bookings = repository.findAllBookings();
                    jsonResponse = convertBookingsToJson(bookings);
                }
                statusCode = 200;
            } else if ("PUT".equalsIgnoreCase(method) && itemPath && pathParts.length == 5 && "guests".equals(pathParts[4])) {
                JsonNode guestNodes = requestJson.get("guests");
                if (guestNodes == null || !guestNodes.isArray()) throw new ValidationException("Il campo guests deve essere un array.");
                List<BookingGuest> guests = new java.util.ArrayList<>();
                for (JsonNode n : guestNodes) {
                    guests.add(new BookingGuest(0,0,field(n,"tipoAlloggiato","tipo_alloggiato"),field(n,"cognome"),field(n,"nome"),field(n,"sesso"),
                        guestDate(n,"dataNascita","data_nascita"),field(n,"comuneNascita","comune_nascita"),field(n,"provinciaNascita","provincia_nascita"),
                        field(n,"statoNascita","stato_nascita"),field(n,"cittadinanza"),field(n,"tipoDocumento","tipo_documento"),
                        field(n,"numeroDocumento","numero_documento"),field(n,"luogoRilascioDocumento","luogo_rilascio_documento")));
                }
                if (!repository.replaceBookingGuests(pathParts[3], guests)) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                jsonResponse = JSON_MAPPER.writeValueAsString(guestPayload(repository.findBookingGuests(pathParts[3])));
            } else if (isBookingCollectionPost(method, itemPath)) {
                String rawCode = extractJsonString(requestJson, "bookingCode", "booking_code");
                String bookingCode = (rawCode == null || rawCode.trim().isEmpty()) ? generateBookingCode() : rawCode;

                Integer roomId = extractJsonInt(requestJson, "roomId", "room_id");
                if (roomId == null || roomId < 1) roomId = 0;

                Integer guests = extractJsonInt(requestJson, "guests");
                if (guests == null) {
                    guests = 1;
                }

                LocalDate checkInDate = extractJsonDate(requestJson, "checkInDate", "check_in_date", "checkIn", "checkin");
                LocalDate checkOutDate = extractJsonDate(requestJson, "checkOutDate", "check_out_date", "checkOut", "checkout");

                String guestNome = extractJsonString(requestJson, "guestNome", "guest_nome", "nome", "firstName", "guestName", "name");
                String guestCognome = extractJsonString(requestJson, "guestCognome", "guest_cognome", "cognome", "lastName", "surname");

                if ((guestCognome == null || guestCognome.trim().isEmpty()) && guestNome != null && guestNome.contains(" ")) {
                    int lastSpaceIdx = guestNome.lastIndexOf(' ');
                    String possibleCognome = guestNome.substring(lastSpaceIdx + 1).trim();
                    String possibleNome = guestNome.substring(0, lastSpaceIdx).trim();
                    if (!possibleNome.isEmpty() && !possibleCognome.isEmpty()) {
                        guestNome = possibleNome;
                        guestCognome = possibleCognome;
                    }
                }

                String guestTelefono = extractJsonString(requestJson, "guestTelefono", "guest_telefono", "telefono", "phone");
                String guestEmail = extractJsonString(requestJson, "guestEmail", "guest_email", "email");
                String orarioArrivo = extractJsonString(requestJson, "orarioArrivo", "orario_arrivo", "arrivalTime", "orario");
                String note = extractJsonString(requestJson, "note", "notes");

                Boolean privacyAcceptedObj = extractJsonBoolean(requestJson, "privacyAccepted", "privacy_accepted", "privacy");
                boolean privacyAccepted = privacyAcceptedObj != null ? privacyAcceptedObj : true;

                Booking booking = new Booking(
                    0,
                    bookingCode,
                    roomId,
                    null,
                    guests,
                    checkInDate,
                    checkOutDate,
                    0,
                    0.0,
                    0.0,
                    guestNome,
                    guestCognome,
                    guestTelefono,
                    guestEmail,
                    orarioArrivo,
                    note,
                    "PENDING",
                    null,
                    0.0,
                    extractJsonString(requestJson, "source", "channel") == null ? "DIRECT" : extractJsonString(requestJson, "source", "channel"),
                    "NOT_CHECKED_IN"
                );

                repository.saveBooking(booking, privacyAccepted);

                List<Booking> allBookings = repository.findAllBookings();
                Booking created = allBookings.stream()
                    .filter(b -> b.bookingCode().equals(bookingCode))
                    .findFirst()
                    .orElse(booking);

                jsonResponse = convertBookingToJson(created);
                statusCode = 201;
            } else if ("PUT".equalsIgnoreCase(method)) {
                String code = pathParts[3];
                Booking old = repository.findBookingByCode(code);
                if (old == null) { sendError(exchange, 404, "Prenotazione non trovata"); return; }
                int roomId = requestedRoomId(requestJson, old.roomId());
                Double touristTax = extractJsonDouble(requestJson,"touristTax","tourist_tax");
                Integer guests = extractJsonInt(requestJson, "guests");
                Double pricePerNight = extractJsonDouble(requestJson, "pricePerNight", "price_per_night");
                Booking changes = new Booking(0, code, roomId, null, guests == null ? old.guests() : guests,
                    extractJsonDate(requestJson,"checkInDate","check_in_date","checkIn","checkin"),
                    extractJsonDate(requestJson,"checkOutDate","check_out_date","checkOut","checkout"), 0,pricePerNight == null ? old.pricePerNight() : pricePerNight,0,
                    extractJsonString(requestJson,"guestNome","guest_nome"),extractJsonString(requestJson,"guestCognome","guest_cognome"),
                    extractJsonString(requestJson,"guestTelefono","guest_telefono"),extractJsonString(requestJson,"guestEmail","guest_email"),
                    extractJsonString(requestJson,"orarioArrivo","orario_arrivo","arrivalTime","orario"),
                    extractJsonString(requestJson,"note","notes"), extractJsonString(requestJson,"status"),null,touristTax,
                    extractJsonString(requestJson,"source","channel"),old.checkinStatus());
                boolean allowAdminOverride = Boolean.TRUE.equals(extractJsonBoolean(requestJson, "allowAdminOverride", "allow_admin_override", "allowOverCapacity", "allow_over_capacity"));
                boolean allowPriceOverride = Boolean.TRUE.equals(extractJsonBoolean(requestJson, "allowPriceOverride", "allow_price_override"));
                boolean allowIncompleteGuest = Boolean.TRUE.equals(extractJsonBoolean(requestJson, "allowIncompleteGuest", "allow_incomplete_guest"));
                if (!repository.updateBooking(code,changes,allowAdminOverride,allowPriceOverride,allowIncompleteGuest)) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                jsonResponse=convertBookingToJson(repository.findBookingByCode(code));
            } else if ("PATCH".equalsIgnoreCase(method)) {
                String code=pathParts[3];
                if (!repository.updateStatus(code,extractJsonString(requestJson,"status"))) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                jsonResponse=convertBookingToJson(repository.findBookingByCode(code));
            } else if ("DELETE".equalsIgnoreCase(method) && pathParts.length == 5 && "permanent".equals(pathParts[4])) {
                if (!repository.deleteBooking(pathParts[3])) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                jsonResponse="{\"deleted\":true}";
            } else if ("DELETE".equalsIgnoreCase(method)) {
                if (!repository.updateStatus(pathParts[3], "CANCELLED")) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                jsonResponse=convertBookingToJson(repository.findBookingByCode(pathParts[3]));
            } else if ("POST".equalsIgnoreCase(method) && "payment-link".equals(pathParts[4])) {
                String code = pathParts[3];
                Booking booking = repository.findBookingByCode(code);
                if (booking == null) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                if ("CONFIRMED".equalsIgnoreCase(booking.status()) || "CANCELLED".equalsIgnoreCase(booking.status())) {
                    sendError(exchange,409,"Non è possibile generare un link per una prenotazione già pagata o annullata."); return;
                }
                Integer requestedRoomId = extractJsonInt(requestJson, "roomId", "room_id");
                Double requestedTouristTax = extractJsonDouble(requestJson, "touristTax", "tourist_tax");
                if ((requestedRoomId != null && requestedRoomId != booking.roomId()) || requestedTouristTax != null) {
                    Booking changes = new Booking(booking.bookingId(), booking.bookingCode(),
                        resolveRoomId(requestedRoomId, booking),
                        booking.roomValue(), booking.guests(), booking.checkInDate(), booking.checkOutDate(),
                        booking.nights(), booking.pricePerNight(), booking.totalPrice(), booking.guestNome(),
                        booking.guestCognome(), booking.guestTelefono(), booking.guestEmail(), booking.orarioArrivo(),
                        booking.note(), booking.status(), booking.createdAt(), requestedTouristTax,
                        booking.source(), booking.checkinStatus());
                    if (!repository.updateBooking(code, changes)) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                    booking = repository.findBookingByCode(code);
                }
                PaymentLinkResult link = paymentLinkService.createPaymentLink(booking);
                if (!repository.updateStatus(code,"PAYMENT_PENDING")) { sendError(exchange,404,"Prenotazione non trovata"); return; }
                jsonResponse = "{\"paymentUrl\":" + escapeJson(link.paymentUrl()) + ",\"status\":\"PAYMENT_PENDING\",\"amount\":" + link.amount() + ",\"currency\":" + escapeJson(link.currency()) + "}";
            } else {
                throw new ValidationException("Metodo non consentito");
            }

            byte[] bytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (ValidationException e) {
            sendError(exchange, 400, e.getMessage() != null ? e.getMessage() : "Validazione non riuscita");
        } catch (IllegalArgumentException e) {
            sendError(exchange, 400, e.getMessage() != null ? e.getMessage() : "Richiesta non valida");
        } catch (RoomNotFoundException e) {
            sendError(exchange, 404, e.getMessage() != null ? e.getMessage() : "Camera non trovata");
        } catch (BookingConflictException | RoomUnavailableException e) {
            sendError(exchange, 409, e.getMessage() != null ? e.getMessage() : "Conflitto nella prenotazione");
        } catch (Exception e) {
            e.printStackTrace();
            String message = "Errore interno del server";
            if (e instanceof DatabaseException || e instanceof SQLException) {
                message = "Errore di connessione o operazione sul database";
            }
            sendError(exchange, 500, message);
        }
    }

    static boolean isBookingCollectionPost(String method, boolean itemPath) {
        return "POST".equalsIgnoreCase(method) && !itemPath;
    }

    static boolean isSupportedBookingRequest(String method, boolean itemPath, String[] pathParts) {
        return "GET".equalsIgnoreCase(method) && (!itemPath || pathParts.length == 5 && "guests".equals(pathParts[4])) ||
            isBookingCollectionPost(method, itemPath) ||
            ("PUT".equalsIgnoreCase(method) || "DELETE".equalsIgnoreCase(method)) && itemPath && pathParts.length == 4 ||
            "DELETE".equalsIgnoreCase(method) && itemPath && pathParts.length == 5 && "permanent".equals(pathParts[4]) ||
            "PUT".equalsIgnoreCase(method) && itemPath && pathParts.length == 5 && "guests".equals(pathParts[4]) ||
            "PATCH".equalsIgnoreCase(method) && itemPath && pathParts.length == 5 && "status".equals(pathParts[4]) ||
            "POST".equalsIgnoreCase(method) && itemPath && pathParts.length == 5 && "payment-link".equals(pathParts[4]);
    }

    static int resolveRoomId(Integer requestedRoomId, Booking existingBooking) {
        return requestedRoomId == null ? existingBooking.roomId() : requestedRoomId;
    }

    static int requestedRoomId(JsonNode json, int existingRoomId) {
        JsonNode room = json.get("roomId");
        if (room == null) room = json.get("room_id");
        if (room == null) return existingRoomId;
        if (room.isNull()) return 0;
        if (!room.isIntegralNumber() || !room.canConvertToInt()) throw new ValidationException("ID camera non valido.");
        int parsed = room.intValue();
        if (parsed < 0) throw new ValidationException("ID camera non valido.");
        return parsed;
    }

    private void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        String errorResponse = "{\"error\":" + escapeJson(message) + "}";
        byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private String generateBookingCode() {
        String chars = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        StringBuilder sb = new StringBuilder("BK-");
        java.util.Random rnd = new java.util.Random();
        for (int i = 0; i < 6; i++) {
            sb.append(chars.charAt(rnd.nextInt(chars.length())));
        }
        return sb.toString();
    }

    static JsonNode parseRequestJson(String requestBody) {
        try {
            JsonNode json = JSON_MAPPER.readTree(requestBody);
            if (json == null || !json.isObject()) {
                throw new ValidationException("Il corpo della richiesta JSON deve essere un oggetto.");
            }
            return json;
        } catch (JsonProcessingException e) {
            throw new ValidationException("Il corpo della richiesta non contiene JSON valido.");
        }
    }

    String extractJsonString(JsonNode json, String... keys) {
        for (String key : keys) {
            JsonNode value = json.get(key);
            if (value != null && !value.isNull() && value.isValueNode()) return value.asText();
        }
        return null;
    }

    Integer extractJsonInt(JsonNode json, String... keys) {
        String val = extractJsonString(json, keys);
        if (val == null || val.isEmpty() || "null".equalsIgnoreCase(val)) return null;
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    Double extractJsonDouble(JsonNode json, String... keys) {
        String val = extractJsonString(json, keys);
        if (val == null || val.isBlank()) return null;
        try { return Double.valueOf(val); } catch (NumberFormatException e) { return null; }
    }

    Boolean extractJsonBoolean(JsonNode json, String... keys) {
        for (String key : keys) {
            JsonNode value = json.get(key);
            if (value == null || value.isNull()) continue;
            if (value.isBoolean()) return value.booleanValue();
            if (value.isTextual()) {
                if ("true".equalsIgnoreCase(value.textValue())) return true;
                if ("false".equalsIgnoreCase(value.textValue())) return false;
            }
            return false;
        }
        return null;
    }

    LocalDate extractJsonDate(JsonNode json, String... keys) {
        String val = extractJsonString(json, keys);
        if (val == null || val.isEmpty() || "null".equalsIgnoreCase(val)) return null;
        try {
            return LocalDate.parse(val);
        } catch (Exception e) {
            return null;
        }
    }

    private String convertBookingToJson(Booking b) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"bookingId\":").append(b.bookingId()).append(",");
        sb.append("\"bookingCode\":").append(escapeJson(b.bookingCode())).append(",");
        sb.append("\"roomId\":").append(b.roomId() > 0 ? b.roomId() : "null").append(",");
        sb.append("\"roomValue\":").append(escapeJson(b.roomValue())).append(",");
        sb.append("\"guests\":").append(b.guests()).append(",");
        sb.append("\"checkInDate\":").append(escapeJson(b.checkInDate() != null ? b.checkInDate().toString() : "")).append(",");
        sb.append("\"checkOutDate\":").append(escapeJson(b.checkOutDate() != null ? b.checkOutDate().toString() : "")).append(",");
        sb.append("\"nights\":").append(b.nights()).append(",");
        sb.append("\"pricePerNight\":").append(b.pricePerNight()).append(",");
        sb.append("\"totalPrice\":").append(b.totalPrice()).append(",");
        double roomTotal = b.nights() * b.pricePerNight();
        sb.append("\"roomTotal\":").append(roomTotal).append(",");
        sb.append("\"touristTax\":").append(b.touristTax() == null ? 0 : b.touristTax()).append(",");
        sb.append("\"guestNome\":").append(escapeJson(b.guestNome())).append(",");
        sb.append("\"guestCognome\":").append(escapeJson(b.guestCognome())).append(",");
        sb.append("\"guestTelefono\":").append(escapeJson(b.guestTelefono())).append(",");
        sb.append("\"guestEmail\":").append(escapeJson(b.guestEmail())).append(",");
        sb.append("\"orarioArrivo\":").append(escapeJson(b.orarioArrivo())).append(",");
        sb.append("\"note\":").append(escapeJson(b.note())).append(",");
        sb.append("\"status\":").append(escapeJson(b.status())).append(",");
        sb.append("\"createdAt\":").append(escapeJson(b.createdAt() != null ? b.createdAt().toString() : ""));
        sb.append(",\"source\":").append(escapeJson(b.source()));
        sb.append(",\"checkinStatus\":").append(escapeJson(b.checkinStatus()));
        sb.append("}");
        return sb.toString();
    }

    private String convertBookingsToJson(List<Booking> bookings) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < bookings.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(convertBookingToJson(bookings.get(i)));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String field(JsonNode node,String... names) {
        for(String name:names) if(node.hasNonNull(name)) return node.get(name).asText();
        return "";
    }
    private static LocalDate guestDate(JsonNode node,String... names) {
        String value=field(node,names); if(value.isBlank()) return null;
        try { return LocalDate.parse(value); } catch(Exception e) { throw new ValidationException("dataNascita deve essere YYYY-MM-DD."); }
    }
    private static List<java.util.Map<String,Object>> guestPayload(List<BookingGuest> guests) {
        return guests.stream().map(g -> {
            java.util.Map<String,Object> m=new java.util.LinkedHashMap<>();
            m.put("guestId",g.guestId()); m.put("bookingId",g.bookingId()); m.put("tipoAlloggiato",g.tipoAlloggiato());
            m.put("cognome",g.cognome()); m.put("nome",g.nome()); m.put("sesso",g.sesso());
            m.put("dataNascita",g.dataNascita()==null?null:g.dataNascita().toString()); m.put("comuneNascita",g.comuneNascita());
            m.put("provinciaNascita",g.provinciaNascita()); m.put("statoNascita",g.statoNascita()); m.put("cittadinanza",g.cittadinanza());
            m.put("tipoDocumento",g.tipoDocumento()); m.put("numeroDocumento",g.numeroDocumento()); m.put("luogoRilascioDocumento",g.luogoRilascioDocumento()); return m;
        }).toList();
    }

    private String escapeJson(String str) {
        if (str == null) return "\"\"";
        return "\"" + str.replace("\\", "\\\\")
                         .replace("\"", "\\\"")
                         .replace("\n", "\\n")
                         .replace("\r", "\\r")
                         .replace("\t", "\\t") + "\"";
    }
}
