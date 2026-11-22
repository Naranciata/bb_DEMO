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

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        String method = exchange.getRequestMethod();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (!"GET".equalsIgnoreCase(method) && !"POST".equalsIgnoreCase(method)) {
            sendError(exchange, 405, "Metodo non consentito");
            return;
        }

        JsonNode requestJson = null;
        if ("POST".equalsIgnoreCase(method)) {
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
                List<Booking> bookings = repository.findAllBookings();
                jsonResponse = convertBookingsToJson(bookings);
                statusCode = 200;
            } else if ("POST".equalsIgnoreCase(method)) {
                String rawCode = extractJsonString(requestJson, "bookingCode", "booking_code");
                String bookingCode = (rawCode == null || rawCode.trim().isEmpty()) ? generateBookingCode() : rawCode;

                Integer roomId = extractJsonInt(requestJson, "roomId", "room_id");
                if (roomId == null) {
                    throw new ValidationException("L'ID della camera (roomId) è obbligatorio.");
                }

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
                    null
                );

                repository.saveBooking(booking, privacyAccepted);

                List<Booking> allBookings = repository.findAllBookings();
                Booking created = allBookings.stream()
                    .filter(b -> b.bookingCode().equals(bookingCode))
                    .findFirst()
                    .orElse(booking);

                jsonResponse = convertBookingToJson(created);
                statusCode = 201;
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
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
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
        sb.append("\"roomId\":").append(b.roomId()).append(",");
        sb.append("\"roomValue\":").append(escapeJson(b.roomValue())).append(",");
        sb.append("\"guests\":").append(b.guests()).append(",");
        sb.append("\"checkInDate\":").append(escapeJson(b.checkInDate() != null ? b.checkInDate().toString() : "")).append(",");
        sb.append("\"checkOutDate\":").append(escapeJson(b.checkOutDate() != null ? b.checkOutDate().toString() : "")).append(",");
        sb.append("\"nights\":").append(b.nights()).append(",");
        sb.append("\"pricePerNight\":").append(b.pricePerNight()).append(",");
        sb.append("\"totalPrice\":").append(b.totalPrice()).append(",");
        sb.append("\"guestNome\":").append(escapeJson(b.guestNome())).append(",");
        sb.append("\"guestCognome\":").append(escapeJson(b.guestCognome())).append(",");
        sb.append("\"guestTelefono\":").append(escapeJson(b.guestTelefono())).append(",");
        sb.append("\"guestEmail\":").append(escapeJson(b.guestEmail())).append(",");
        sb.append("\"orarioArrivo\":").append(escapeJson(b.orarioArrivo())).append(",");
        sb.append("\"note\":").append(escapeJson(b.note())).append(",");
        sb.append("\"createdAt\":").append(escapeJson(b.createdAt() != null ? b.createdAt().toString() : ""));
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

    private String escapeJson(String str) {
        if (str == null) return "\"\"";
        return "\"" + str.replace("\\", "\\\\")
                         .replace("\"", "\\\"")
                         .replace("\n", "\\n")
                         .replace("\r", "\\r")
                         .replace("\t", "\\t") + "\"";
    }
}
