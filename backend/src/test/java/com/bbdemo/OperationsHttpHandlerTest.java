package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class OperationsHttpHandlerTest {
    @Test void otaListingIncludesAirbnbBookingsAsReservationsWithoutDuplicateLinkedBlocks() {
        LocalDate arrival = LocalDate.of(2031, 10, 4);
        Booking booking = new Booking(7, "BK-ABC123", 2, "deluxe", 2, arrival, arrival.plusDays(2),
            2, 95, 190, "Ada", "Lovelace", "", "", "", "", "CONFIRMED", null, 0.0,
            "AIRBNB", "NOT_CHECKED_IN");
        ExternalReservationService.Block linkedBlock = new ExternalReservationService.Block(12, 2, arrival,
            arrival.plusDays(2), "AIRBNB", "B:BK-ABC123|external-7");

        List<java.util.Map<String,Object>> entries = OperationsHttpHandler.otaPayload(List.of(booking), List.of(linkedBlock));

        assertEquals(1, entries.size());
        assertEquals("AIRBNB", entries.get(0).get("source"));
        assertEquals("BK-ABC123", entries.get(0).get("externalId"));
        assertEquals(2, entries.get(0).get("roomId"));
    }

    @Test void otaListingOmitsCancelledBookingAndItsLinkedBlock() {
        LocalDate arrival = LocalDate.of(2031, 8, 12);
        Booking cancelled = new Booking(7, "BK-ABC123", 2, "deluxe", 2, arrival, arrival.plusDays(2),
            2, 95, 190, "Ada", "Lovelace", "", "", "", "", "CANCELLED", null, 0.0,
            "BOOKING", "NOT_CHECKED_IN");
        ExternalReservationService.Block linkedBlock = new ExternalReservationService.Block(15, 2, arrival,
            arrival.plusDays(2), "BOOKING", "B:BK-ABC123|external-15");

        assertTrue(OperationsHttpHandler.otaPayload(List.of(cancelled), List.of(linkedBlock)).isEmpty());
    }

    @Test void endpointPayloadsSerializeDatesAsStringsAndIncludePersistedOtaBookings() throws Exception {
        LocalDate arrival = LocalDate.of(2032, 4, 10);
        Booking externalBooking = new Booking(1, "BK-ABC123", 4, "room", 2, arrival,
            arrival.plusDays(2), 2, 90, 180, "Ada", "Lovelace", "", "", "", "",
            "CONFIRMED", null, 0.0, "BOOKING", "NOT_CHECKED_IN");
        ExternalReservationService.Block dateBlock = new ExternalReservationService.Block(
            17, 5, arrival.plusDays(3), arrival.plusDays(5), "ICAL", null);

        List<java.util.Map<String, Object>> payload = OperationsHttpHandler.otaPayload(
            List.of(externalBooking), List.of(dateBlock));
        String json = new ObjectMapper().writeValueAsString(payload);
        assertTrue(json.contains("\"checkIn\":\"2032-04-10\""));
        assertTrue(json.contains("\"source\":\"BOOKING\""));
        assertTrue(json.contains("\"externalId\":\"BK-ABC123\""));
        assertTrue(json.contains("\"source\":\"ICAL\""));
        assertTrue(json.contains("\"id\":17"));
        assertTrue(json.contains("\"checkinStatus\":\"NOT_CHECKED_IN\""));

        String statusJson = new ObjectMapper().writeValueAsString(
            OperationsHttpHandler.checkinStatusPayload("BK-ABC123", "DOCUMENTS_VERIFIED"));
        assertTrue(statusJson.contains("\"checkinStatus\":\"DOCUMENTS_VERIFIED\""));
        assertTrue(statusJson.contains("\"bookingCode\":\"BK-ABC123\""));
    }

    @Test void iCalendarFeedContainsExclusiveBusyDateRangesForTheRoom() {
        LocalDate arrival = LocalDate.of(2032, 9, 14);
        String calendar = IcalHttpHandler.renderCalendar(4, List.of(
            new BookingRepository.BusyPeriod(4, arrival, arrival.plusDays(2), "DIRECT", "BK-ABC123"),
            new BookingRepository.BusyPeriod(4, arrival.plusDays(3), arrival.plusDays(4), "ICAL", "feed-1")
        ));

        assertTrue(calendar.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n"));
        assertTrue(calendar.contains("DTSTART;VALUE=DATE:20320914\r\nDTEND;VALUE=DATE:20320916\r\n"));
        assertTrue(calendar.contains("SUMMARY:Occupato - DIRECT\r\n"));
        assertTrue(calendar.contains("SUMMARY:Occupato - ICAL\r\n"));
        assertTrue(calendar.endsWith("END:VCALENDAR\r\n"));
    }

    @Test void otaBlocksHaveCheckinIdentityAndSimulatedExportData() {
        ExternalReservationService.Block block = new ExternalReservationService.Block(28, 2,
            LocalDate.of(2032, 10, 3), LocalDate.of(2032, 10, 5), "BOOKING", "Rif. ospite OTA");
        assertEquals(28, OperationsHttpHandler.syntheticOtaBlockId("OTA-28"));
        Booking synthetic = OperationsHttpHandler.bookingForOtaBlock(block);
        assertEquals("NOT_CHECKED_IN", synthetic.checkinStatus());
        assertTrue(CheckinService.alloggiatiPreview(synthetic).contains("Rif. ospite OTA"));

        ExternalReservationService.updateCheckinStatus(block.id(), "DOCUMENTS_VERIFIED");
        assertEquals("DOCUMENTS_VERIFIED", ExternalReservationService.checkinStatus(block.id()));
        assertEquals("DOCUMENTS_VERIFIED", OperationsHttpHandler.bookingForOtaBlock(block).checkinStatus());
        ExternalReservationService.forgetCheckinStatus(block.id());
        assertEquals("NOT_CHECKED_IN", ExternalReservationService.checkinStatus(block.id()));
    }

    @Test void exposesOtaBlockListAndValidatesCheckinRequestOverHttp() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/ota", new OperationsHttpHandler(true, List::of, List::of,
            (code, status) -> false, id -> id == 17));
        server.createContext("/api/checkin", new OperationsHttpHandler(false, List::of, List::of,
            (code, status) -> "BK-ABC123".equals(code) && "DOCUMENTS_VERIFIED".equals(CheckinService.normalizeStatus(status))));
        server.createContext("/api/ical", new IcalHttpHandler(roomId -> List.of(
            new BookingRepository.BusyPeriod(roomId, LocalDate.of(2032, 4, 10), LocalDate.of(2032, 4, 12), "BOOKING", "BK-ABC123"))));
        server.start();
        try {
            HttpClient client = HttpClient.newHttpClient();
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            HttpResponse<String> blocks = client.send(HttpRequest.newBuilder(URI.create(base + "/api/ota"))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, blocks.statusCode());
            assertTrue(blocks.body().startsWith("["));
            HttpResponse<String> deleted = client.send(HttpRequest.newBuilder(URI.create(base + "/api/ota/17"))
                .DELETE().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, deleted.statusCode());
            assertTrue(deleted.body().contains("\"deleted\":true"));
            HttpResponse<String> calendar = client.send(HttpRequest.newBuilder(URI.create(base + "/api/ical/room/4.ics"))
                .GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, calendar.statusCode());
            assertTrue(calendar.headers().firstValue("Content-Type").orElse("").startsWith("text/calendar; charset=utf-8"));
            assertTrue(calendar.body().contains("DTSTART;VALUE=DATE:20320410"));
            HttpResponse<String> invalid = client.send(HttpRequest.newBuilder(URI.create(base + "/api/checkin/BK-ABC123/status"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{bad"))
                .build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(400, invalid.statusCode());
            assertTrue(invalid.body().contains("JSON non valido"));

            HttpResponse<String> updated = client.send(HttpRequest.newBuilder(URI.create(base + "/api/checkin/BK-ABC123/status"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"checkinStatus\":\"documents_verified\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, updated.statusCode());
            assertTrue(updated.body().contains("\"checkinStatus\":\"DOCUMENTS_VERIFIED\""));
        } finally { server.stop(0); }
    }
}
