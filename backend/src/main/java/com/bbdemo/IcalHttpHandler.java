package com.bbdemo;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Serves a read-only iCalendar feed for a room. */
public class IcalHttpHandler implements HttpHandler {
    @FunctionalInterface interface BusyPeriodReader { List<BookingRepository.BusyPeriod> find(int roomId) throws SQLException; }
    private static final DateTimeFormatter ICS_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final DateTimeFormatter ICS_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private final BusyPeriodReader busyPeriodReader;

    public IcalHttpHandler() { this(IcalHttpHandler::readFromDatabase); }

    IcalHttpHandler(BusyPeriodReader busyPeriodReader) { this.busyPeriodReader = busyPeriodReader; }

    @Override public void handle(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) { exchange.sendResponseHeaders(204, -1); return; }
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            send(exchange, 405, "text/plain; charset=utf-8", "Method Not Allowed\r\n");
            return;
        }
        String[] parts = exchange.getRequestURI().getPath().split("/");
        if (parts.length != 5 || !"room".equals(parts[3]) || !parts[4].endsWith(".ics")) {
            send(exchange, 404, "text/plain; charset=utf-8", "Not Found\r\n");
            return;
        }
        int roomId;
        try { roomId = Integer.parseInt(parts[4].substring(0, parts[4].length() - 4)); }
        catch (NumberFormatException e) {
            send(exchange, 400, "text/plain; charset=utf-8", "Invalid room id\r\n");
            return;
        }
        if (roomId < 1) {
            send(exchange, 400, "text/plain; charset=utf-8", "Invalid room id\r\n");
            return;
        }
        try {
            send(exchange, 200, "text/calendar; charset=utf-8", renderCalendar(roomId, busyPeriodReader.find(roomId)));
        } catch (Exception e) {
            send(exchange, 500, "text/plain; charset=utf-8", "Unable to load calendar\r\n");
        }
    }

    static String renderCalendar(int roomId, List<BookingRepository.BusyPeriod> periods) {
        StringBuilder calendar = new StringBuilder();
        calendar.append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//BBDemo//Room Availability//IT\r\n")
            .append("CALSCALE:GREGORIAN\r\nMETHOD:PUBLISH\r\n");
        String stamp = LocalDateTime.now(ZoneOffset.UTC).format(ICS_TIMESTAMP);
        int index = 0;
        for (BookingRepository.BusyPeriod period : periods) {
            if (period.checkIn() == null || period.checkOut() == null || !period.checkOut().isAfter(period.checkIn())) continue;
            String uid = Integer.toHexString(java.util.Objects.hash(roomId, period.checkIn(), period.checkOut(), period.source(), period.reference(), index++));
            String source = period.source() == null || period.source().isBlank() ? "BOOKING" : period.source();
            calendar.append("BEGIN:VEVENT\r\nUID:").append(uid).append("@bbdemo\r\n")
                .append("DTSTAMP:").append(stamp).append("\r\n")
                .append("DTSTART;VALUE=DATE:").append(ICS_DATE.format(period.checkIn())).append("\r\n")
                .append("DTEND;VALUE=DATE:").append(ICS_DATE.format(period.checkOut())).append("\r\n")
                .append("SUMMARY:Occupato - ").append(escapeIcs(source)).append("\r\n")
                .append("END:VEVENT\r\n");
        }
        return calendar.append("END:VCALENDAR\r\n").toString();
    }

    private static String escapeIcs(String value) {
        return value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
            .replace("\r", "").replace("\n", "\\n");
    }

    private static List<BookingRepository.BusyPeriod> readFromDatabase(int roomId) throws SQLException {
        try (Connection connection = DatabaseConfig.getConnection()) {
            return new BookingRepository(connection).findBusyPeriods(roomId);
        }
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }
}
