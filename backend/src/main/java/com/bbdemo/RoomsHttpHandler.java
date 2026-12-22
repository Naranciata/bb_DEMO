package com.bbdemo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class RoomsHttpHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        String method = exchange.getRequestMethod();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String requestPath = exchange.getRequestURI().getPath();
        if ("PUT".equalsIgnoreCase(method) && requestPath.matches("/api/rooms/[0-9]+/price")) {
            try {
                int id = Integer.parseInt(requestPath.split("/")[3]);
                JsonNode body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(exchange.getRequestBody());
                BigDecimal price = body.path("newPrice").decimalValue();
                if (price.signum() < 0) throw new ValidationException("Il prezzo deve essere >= 0.");
                try (Connection c = DatabaseConfig.getConnection();
                     java.sql.PreparedStatement s = c.prepareStatement("UPDATE rooms SET base_price=CASE WHEN ? < current_price AND (base_price IS NULL OR base_price <= current_price) THEN current_price WHEN ? >= COALESCE(base_price,current_price) THEN NULL ELSE base_price END, current_price=?, price_per_night=? WHERE room_id=?")) {
                    s.setBigDecimal(1, price); s.setBigDecimal(2, price); s.setBigDecimal(3, price); s.setBigDecimal(4, price); s.setInt(5, id);
                    if (s.executeUpdate() == 0) throw new RoomNotFoundException("Camera non trovata.");
                }
                respond(exchange, 200, "{\"updated\":true}"); return;
            } catch (Exception ex) { respond(exchange, ex instanceof RoomNotFoundException ? 404 : 400, "{\"error\":" + escapeJson(ex.getMessage()) + "}"); return; }
        }

        // GET /api/rooms/{id}/rate?date=YYYY-MM-DD  oppure  GET /api/rooms/{code}/rate?date=YYYY-MM-DD
        if ("GET".equalsIgnoreCase(method) && requestPath.matches("/api/rooms/.+/rate")) {
            try {
                String[] parts = requestPath.split("/");
                // /api/rooms/{id}/rate  -> parts[3] = id/code
                String roomIdentifier = parts[3];
                String query = exchange.getRequestURI().getQuery();
                String dateParam = null;
                if (query != null) {
                    for (String param : query.split("&")) {
                        String[] pair = param.split("=");
                        if (pair.length == 2 && "date".equals(pair[0])) {
                            dateParam = java.net.URLDecoder.decode(pair[1], StandardCharsets.UTF_8.name());
                        }
                    }
                }
                if (dateParam == null || dateParam.isBlank()) {
                    throw new ValidationException("Il parametro 'date' (formato YYYY-MM-DD) è obbligatorio.");
                }
                LocalDate date;
                try {
                    date = LocalDate.parse(dateParam, DateTimeFormatter.ISO_LOCAL_DATE);
                } catch (DateTimeParseException e) {
                    throw new ValidationException("Formato data non valido. Usare YYYY-MM-DD.");
                }

                try (Connection c = DatabaseConfig.getConnection()) {
                    // 1. Try daily_rates
                    BigDecimal dailyPrice = null;
                    try (PreparedStatement pr = c.prepareStatement("SELECT price FROM daily_rates WHERE room_id=(SELECT room_id FROM rooms WHERE room_id=? OR room_code=?) AND rate_date=?")) {
                        pr.setInt(1, parseIdSafe(roomIdentifier));
                        pr.setString(2, roomIdentifier);
                        pr.setDate(3, java.sql.Date.valueOf(date));
                        try (ResultSet rs = pr.executeQuery()) {
                            if (rs.next()) {
                                dailyPrice = rs.getBigDecimal("price");
                            }
                        }
                    }
                    // 2. Fallback: current_price from rooms
                    BigDecimal fallbackPrice;
                    try (PreparedStatement fr = c.prepareStatement("SELECT current_price FROM rooms WHERE room_id=? OR room_code=?")) {
                        fr.setInt(1, parseIdSafe(roomIdentifier));
                        fr.setString(2, roomIdentifier);
                        try (ResultSet rs = fr.executeQuery()) {
                            if (!rs.next()) throw new RoomNotFoundException("Camera non trovata con identificatore: " + escapeJson(roomIdentifier));
                            fallbackPrice = rs.getBigDecimal("current_price");
                        }
                    }
                    if (dailyPrice != null) {
                        String json = "{\"roomId\":" + parseIdSafe(roomIdentifier) + ",\"roomCode\":" + escapeJson(roomIdentifier) + ",\"date\":\"" + dateParam + "\",\"price\":" + dailyPrice + ",\"source\":\"daily_rate\"}";
                        respond(exchange, 200, json);
                    } else {
                        String json = "{\"roomId\":" + parseIdSafe(roomIdentifier) + ",\"roomCode\":" + escapeJson(roomIdentifier) + ",\"date\":\"" + dateParam + "\",\"price\":" + fallbackPrice + ",\"source\":\"base_price\"}";
                        respond(exchange, 200, json);
                    }
                    return;
                }
            } catch (ValidationException | RoomNotFoundException e) {
                respond(exchange, e instanceof RoomNotFoundException ? 404 : 400, "{\"error\":" + escapeJson(e.getMessage()) + "}");
                return;
            } catch (Exception e) {
                e.printStackTrace();
                respond(exchange, 500, "{\"error\":\"Errore interno del server\"}");
                return;
            }
        }

        if (!"GET".equalsIgnoreCase(method)) {
            String errorResponse = "{\"error\":" + escapeJson("Metodo non consentito") + "}";
            byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(405, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            return;
        }

        try (Connection connection = DatabaseConfig.getConnection()) {
            BookingRepository repository = new BookingRepository(connection);
            
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getQuery();
            Integer roomId = null;

            // 1. Check query parameter ?id=...
            if (query != null) {
                for (String param : query.split("&")) {
                    String[] pair = param.split("=");
                    if (pair.length == 2 && "id".equals(pair[0])) {
                        try {
                            roomId = Integer.parseInt(pair[1]);
                        } catch (NumberFormatException e) {
                            throw new ValidationException("ID camera non valido: " + pair[1]);
                        }
                    }
                }
            }

            // 2. Check path segment /api/rooms/{id}
            if (roomId == null) {
                if (path != null && path.startsWith("/api/rooms/")) {
                    String subPath = path.substring("/api/rooms/".length());
                    if (!subPath.isEmpty() && !subPath.equals("/")) {
                        if (subPath.endsWith("/")) {
                            subPath = subPath.substring(0, subPath.length() - 1);
                        }
                        if (!subPath.isEmpty()) {
                            try {
                                roomId = Integer.parseInt(subPath);
                            } catch (NumberFormatException e) {
                                throw new ValidationException("ID camera non valido: " + subPath);
                            }
                        }
                    }
                }
            }

            String jsonResponse;
            if (roomId != null) {
                Room room = repository.findRoomById(roomId);
                if (room == null) {
                    throw new RoomNotFoundException("Camera non trovata con ID: " + roomId);
                }
                jsonResponse = convertRoomToJson(room);
            } else {
                List<Room> rooms = repository.findAllRooms();
                jsonResponse = convertRoomsToJson(rooms);
            }

            byte[] bytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (ValidationException e) {
            String message = e.getMessage() != null ? e.getMessage() : "Validazione non riuscita";
            String errorResponse = "{\"error\":" + escapeJson(message) + "}";
            byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(400, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IllegalArgumentException e) {
            String message = e.getMessage() != null ? e.getMessage() : "Richiesta non valida";
            String errorResponse = "{\"error\":" + escapeJson(message) + "}";
            byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(400, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (RoomNotFoundException e) {
            String message = e.getMessage() != null ? e.getMessage() : "Camera non trovata";
            String errorResponse = "{\"error\":" + escapeJson(message) + "}";
            byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(404, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (BookingConflictException | RoomUnavailableException e) {
            String message = e.getMessage() != null ? e.getMessage() : "Conflitto nella prenotazione";
            String errorResponse = "{\"error\":" + escapeJson(message) + "}";
            byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(409, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (Exception e) {
            e.printStackTrace(); // Log server-side
            String message = "Errore interno del server";
            if (e instanceof DatabaseException || e instanceof java.sql.SQLException) {
                message = "Errore di connessione o operazione sul database";
            }
            String errorResponse = "{\"error\":" + escapeJson(message) + "}";
            byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(500, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    private void respond(HttpExchange exchange, int status, String payload) throws IOException {
        byte[] bytes=payload.getBytes(StandardCharsets.UTF_8); exchange.getResponseHeaders().set("Content-Type","application/json; charset=UTF-8"); exchange.sendResponseHeaders(status,bytes.length); try(OutputStream out=exchange.getResponseBody()){out.write(bytes);}
    }

    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, PUT, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private String convertRoomToJson(Room r) {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"roomId\":").append(r.roomId()).append(",");
        sb.append("\"roomCode\":").append(escapeJson(r.roomCode())).append(",");
        sb.append("\"roomName\":").append(escapeJson(r.roomName())).append(",");
        sb.append("\"pricePerNight\":").append(r.currentPrice()).append(",");
        sb.append("\"currentPrice\":").append(r.currentPrice()).append(",");
        sb.append("\"previousPrice\":").append(r.previousPrice()!=null && r.previousPrice()>r.currentPrice()?r.previousPrice():"null").append(",");
        sb.append("\"availableUnits\":").append(r.availableUnits()).append(",\"totalUnits\":").append(r.totalUnits()).append(",");
        sb.append("\"status\":").append(escapeJson(r.status())).append(",");
        sb.append("\"category\":").append(escapeJson(r.category())).append(",");
        sb.append("\"maxOccupancy\":").append(r.maxOccupancy());
        sb.append("}");
        return sb.toString();
    }

    private String convertRoomsToJson(List<Room> rooms) {
        StringBuilder sb = new StringBuilder();
        sb.append("[");
        for (int i = 0; i < rooms.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(convertRoomToJson(rooms.get(i)));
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

    /**
     * Tenta di parsare l'identificatore come intero (room_id).
     * Se non è un numero puro, restituisce -1 per indicare che è un room_code (stringa).
     */
    private int parseIdSafe(String identifier) {
        try {
            return Integer.parseInt(identifier);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
