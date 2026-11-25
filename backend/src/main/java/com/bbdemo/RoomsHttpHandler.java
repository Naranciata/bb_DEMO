package com.bbdemo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;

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
}
