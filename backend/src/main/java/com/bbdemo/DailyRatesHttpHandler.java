package com.bbdemo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class DailyRatesHttpHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);
        String method = exchange.getRequestMethod();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        String path = exchange.getRequestURI().getPath();

        switch (method.toUpperCase()) {
            case "GET" -> handleGet(exchange, path);
            case "POST" -> handlePost(exchange);
            case "PUT" -> handlePut(exchange);
            case "DELETE" -> handleDelete(exchange);
            default -> {
                String errorResponse = "{\"error\":\"Metodo non consentito\"}";
                byte[] bytes = errorResponse.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                exchange.sendResponseHeaders(405, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        }
    }

    private void handleGet(HttpExchange exchange, String path) throws IOException {
        try (Connection conn = DatabaseConfig.getConnection()) {
            String query;
            PreparedStatement stmt;

            // /api/daily-rates?roomId=N → filter by room
            String queryStr = exchange.getRequestURI().getQuery();
            Integer roomIdParam = parseRoomIdParam(queryStr);

            if (roomIdParam != null) {
                query = "SELECT dr.rate_id, dr.room_id, r.room_code, dr.rate_date, dr.price " +
                        "FROM daily_rates dr JOIN rooms r ON dr.room_id = r.room_id " +
                        "WHERE dr.room_id = ? ORDER BY dr.rate_date";
                stmt = conn.prepareStatement(query);
                stmt.setInt(1, roomIdParam);
            } else {
                query = "SELECT dr.rate_id, dr.room_id, r.room_code, dr.rate_date, dr.price " +
                        "FROM daily_rates dr JOIN rooms r ON dr.room_id = r.room_id " +
                        "ORDER BY dr.room_id, dr.rate_date";
                stmt = conn.prepareStatement(query);
            }

            StringBuilder sb = new StringBuilder("[");
            try (ResultSet rs = stmt.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    if (!first) sb.append(",");
                    first = false;
                    int rateId = rs.getInt("rate_id");
                    int roomId = rs.getInt("room_id");
                    String roomCode = rs.getString("room_code");
                    String date = rs.getDate("rate_date").toString();
                    BigDecimal price = rs.getBigDecimal("price");
                    sb.append("{").append("\"rateId\":").append(rateId).append(",")
                      .append("\"roomId\":").append(roomId).append(",")
                      .append("\"roomCode\":").append(escapeJson(roomCode)).append(",")
                      .append("\"date\":\"").append(date).append("\",")
                      .append("\"price\":").append(price).append("}");
                }
            }
            sb.append("]");

            respond(exchange, 200, sb.toString());
        } catch (Exception e) {
            e.printStackTrace();
            respond(exchange, 500, "{\"error\":\"Errore interno del server\"}");
        }
    }

    private void handlePost(HttpExchange exchange) throws IOException {
        try {
            JsonNode body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(exchange.getRequestBody());

            int roomId = body.path("roomId").asInt();
            if (roomId <= 0) throw new ValidationException("roomId è obbligatorio.");

            String dateStr = body.path("date").asText();
            if (dateStr == null || dateStr.isBlank()) throw new ValidationException("date è obbligatorio (YYYY-MM-DD).");
            LocalDate date;
            try {
                date = LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException e) {
                throw new ValidationException("Formato data non valido. Usare YYYY-MM-DD.");
            }

            BigDecimal price = body.path("price").decimalValue();
            if (price == null || price.signum() < 0) throw new ValidationException("price deve essere un numero >= 0.");

            try (Connection conn = DatabaseConfig.getConnection()) {
                // Verify room exists
                try (PreparedStatement vr = conn.prepareStatement("SELECT room_id FROM rooms WHERE room_id = ?")) {
                    vr.setInt(1, roomId);
                    try (ResultSet rs = vr.executeQuery()) {
                        if (!rs.next()) throw new RoomNotFoundException("Camera non trovata con ID: " + roomId);
                    }
                }

                try (PreparedStatement stmt = conn.prepareStatement(
                        "INSERT INTO daily_rates (room_id, rate_date, price) VALUES (?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE price = VALUES(price)")) {
                    stmt.setInt(1, roomId);
                    stmt.setDate(2, java.sql.Date.valueOf(date));
                    stmt.setBigDecimal(3, price);
                    stmt.executeUpdate();
                }
            }

            respond(exchange, 201, "{\"created\":true,\"roomId\":" + roomId + ",\"date\":\"" + dateStr + "\",\"price\":" + price + "}");
        } catch (ValidationException | RoomNotFoundException e) {
            respond(exchange, e instanceof RoomNotFoundException ? 404 : 400, "{\"error\":" + escapeJson(e.getMessage()) + "}");
        } catch (Exception e) {
            e.printStackTrace();
            respond(exchange, 500, "{\"error\":\"Errore interno del server\"}");
        }
    }

    private void handlePut(HttpExchange exchange) throws IOException {
        try {
            JsonNode body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(exchange.getRequestBody());

            int roomId = body.path("roomId").asInt();
            if (roomId <= 0) throw new ValidationException("roomId è obbligatorio.");

            String dateStr = body.path("date").asText();
            if (dateStr == null || dateStr.isBlank()) throw new ValidationException("date è obbligatorio (YYYY-MM-DD).");
            LocalDate date;
            try {
                date = LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException e) {
                throw new ValidationException("Formato data non valido. Usare YYYY-MM-DD.");
            }

            BigDecimal price = body.path("price").decimalValue();
            if (price == null || price.signum() < 0) throw new ValidationException("price deve essere un numero >= 0.");

            try (Connection conn = DatabaseConfig.getConnection()) {
                // Upsert: insert or update the daily rate for this room and date
                try (PreparedStatement stmt = conn.prepareStatement(
                        "INSERT INTO daily_rates (room_id, rate_date, price) VALUES (?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE price = VALUES(price)")) {
                    stmt.setInt(1, roomId);
                    stmt.setDate(2, java.sql.Date.valueOf(date));
                    stmt.setBigDecimal(3, price);
                    stmt.executeUpdate();
                }
            }

            respond(exchange, 200, "{\"updated\":true,\"roomId\":" + roomId + ",\"date\":\"" + dateStr + "\",\"price\":" + price + "}");
        } catch (ValidationException | RoomNotFoundException e) {
            respond(exchange, e instanceof RoomNotFoundException ? 404 : 400, "{\"error\":" + escapeJson(e.getMessage()) + "}");
        } catch (Exception e) {
            e.printStackTrace();
            respond(exchange, 500, "{\"error\":\"Errore interno del server\"}");
        }
    }

    private void handleDelete(HttpExchange exchange) throws IOException {
        try {
            JsonNode body = new com.fasterxml.jackson.databind.ObjectMapper().readTree(exchange.getRequestBody());

            int roomId = body.path("roomId").asInt();
            if (roomId <= 0) throw new ValidationException("roomId è obbligatorio.");

            String dateStr = body.path("date").asText();
            if (dateStr == null || dateStr.isBlank()) throw new ValidationException("date è obbligatorio (YYYY-MM-DD).");
            LocalDate date;
            try {
                date = LocalDate.parse(dateStr, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException e) {
                throw new ValidationException("Formato data non valido. Usare YYYY-MM-DD.");
            }

            try (Connection conn = DatabaseConfig.getConnection()) {
                try (PreparedStatement stmt = conn.prepareStatement(
                        "DELETE FROM daily_rates WHERE room_id = ? AND rate_date = ?")) {
                    stmt.setInt(1, roomId);
                    stmt.setDate(2, java.sql.Date.valueOf(date));
                    if (stmt.executeUpdate() == 0) throw new ValidationException("Nessuna tariffa giornaliera trovata per questa camera e data.");
                }
            }

            respond(exchange, 200, "{\"deleted\":true,\"roomId\":" + roomId + ",\"date\":\"" + dateStr + "\"}");
        } catch (ValidationException e) {
            respond(exchange, 400, "{\"error\":" + escapeJson(e.getMessage()) + "}");
        } catch (Exception e) {
            e.printStackTrace();
            respond(exchange, 500, "{\"error\":\"Errore interno del server\"}");
        }
    }

    private Integer parseRoomIdParam(String query) {
        if (query == null) return null;
        for (String param : query.split("&")) {
            String[] pair = param.split("=");
            if (pair.length == 2 && "roomId".equals(pair[0])) {
                try {
                    return Integer.parseInt(pair[1]);
                } catch (NumberFormatException e) {
                    // ignore
                }
            }
        }
        return null;
    }

    private void respond(HttpExchange exchange, int status, String payload) throws IOException {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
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
