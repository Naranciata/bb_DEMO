package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BookingsHttpHandlerTest {
    private final BookingsHttpHandler handler = new BookingsHttpHandler();

    @Test
    void parsesQuotedEscapedAndAccentedTextAndExistingAliases() {
        JsonNode json = BookingsHttpHandler.parseRequestJson(
            "{\"guestNome\":\"D'Angelo, \\\"Lu\\\\ca\\\\n\\u00e8\",\"note\":\"caff\\u00e8\\tpronto\",\"room_id\":12,\"checkin\":\"2030-03-04\"}"
        );

        assertEquals("D'Angelo, \"Lu\\ca\\nè", handler.extractJsonString(json, "guestNome"));
        assertEquals("caffè\tpronto", handler.extractJsonString(json, "note"));
        assertEquals(12, handler.extractJsonInt(json, "roomId", "room_id"));
        assertEquals(LocalDate.of(2030, 3, 4), handler.extractJsonDate(json, "checkInDate", "checkin"));
    }

    @Test
    void missingNullAndInvalidFieldsAreHandledAsAbsentOrRejectedValues() {
        JsonNode json = BookingsHttpHandler.parseRequestJson(
            "{\"guestNome\":null,\"roomId\":\"non-numerico\",\"guests\":2.5,\"checkInDate\":\"domani\",\"privacyAccepted\":\"forse\"}"
        );

        assertNull(handler.extractJsonString(json, "guestNome"));
        assertNull(handler.extractJsonString(json, "missing"));
        assertNull(handler.extractJsonInt(json, "roomId"));
        assertNull(handler.extractJsonInt(json, "guests"));
        assertNull(handler.extractJsonDate(json, "checkInDate"));
        assertFalse(handler.extractJsonBoolean(json, "privacyAccepted"));
        assertNull(handler.extractJsonDate(json, "missingDate"));
        assertNull(handler.extractJsonBoolean(json, "missingPrivacy"));
    }

    @Test
    void parsesBooleanAndNullValues() {
        JsonNode json = BookingsHttpHandler.parseRequestJson(
            "{\"privacyAccepted\":true,\"privacy_accepted\":false,\"note\":null}"
        );

        assertTrue(handler.extractJsonBoolean(json, "privacyAccepted"));
        assertFalse(handler.extractJsonBoolean(json, "privacy_accepted"));
        assertNull(handler.extractJsonString(json, "note"));
    }

    @Test
    void rejectsMalformedTrailingAndNonObjectJson() {
        assertThrows(ValidationException.class, () -> BookingsHttpHandler.parseRequestJson("{\"roomId\":1"));
        assertThrows(ValidationException.class, () -> BookingsHttpHandler.parseRequestJson("{} {}"));
        assertThrows(ValidationException.class, () -> BookingsHttpHandler.parseRequestJson("[]"));
    }

    @Test
    void malformedPostReturnsBadRequestWithoutOpeningDatabase() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/bookings", handler);
        server.start();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/bookings"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{malformed", java.nio.charset.StandardCharsets.UTF_8))
                .build();

            HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

            assertEquals(400, response.statusCode());
            assertTrue(response.body().contains("JSON valido"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void acceptsUpdateAndStatusPayloadsAndRejectsInvalidStatusAtRepositoryBoundary() {
        JsonNode update = BookingsHttpHandler.parseRequestJson("{\"roomId\":2,\"checkInDate\":\"2030-05-01\",\"checkOutDate\":\"2030-05-03\",\"orarioArrivo\":\"17:00\",\"note\":\"richiesta\",\"status\":\"CONFIRMED\"}");
        assertEquals(2, handler.extractJsonInt(update,"roomId"));
        assertEquals(LocalDate.of(2030,5,1),handler.extractJsonDate(update,"checkInDate"));
        assertEquals("CONFIRMED",handler.extractJsonString(update,"status"));

        JsonNode patch = BookingsHttpHandler.parseRequestJson("{\"status\":\"CANCELLED\"}");
        assertEquals("CANCELLED",handler.extractJsonString(patch,"status"));
        assertThrows(ValidationException.class, () -> new BookingRepository(null).updateStatus("BK-ABC123","UNKNOWN"));
    }

    @Test
    void capacityBypassMustBeExplicitlyEnabledInUpdatePayload() {
        JsonNode normal = BookingsHttpHandler.parseRequestJson("{\"roomId\":2}");
        JsonNode bypass = BookingsHttpHandler.parseRequestJson("{\"roomId\":2,\"allowOverCapacity\":true}");
        JsonNode snakeCase = BookingsHttpHandler.parseRequestJson("{\"allow_over_capacity\":true}");
        assertFalse(Boolean.TRUE.equals(handler.extractJsonBoolean(normal, "allowOverCapacity", "allow_over_capacity")));
        assertTrue(Boolean.TRUE.equals(handler.extractJsonBoolean(bypass, "allowOverCapacity", "allow_over_capacity")));
        assertTrue(Boolean.TRUE.equals(handler.extractJsonBoolean(snakeCase, "allowOverCapacity", "allow_over_capacity")));
    }

    @Test
    void adminUpdatePayloadCarriesEditableBookingFieldsAndOverrideFlag() {
        JsonNode update = BookingsHttpHandler.parseRequestJson("{\"roomId\":4,\"guests\":3,\"guestNome\":\"Ada\",\"guestCognome\":\"Lovelace\",\"guestEmail\":\"ada@example.test\",\"guestTelefono\":\"+39123456789\",\"source\":\"AIRBNB\",\"pricePerNight\":123.45,\"touristTax\":20.25,\"allowAdminOverride\":true}");
        assertEquals(4, handler.extractJsonInt(update, "roomId"));
        assertEquals(3, handler.extractJsonInt(update, "guests"));
        assertEquals("Ada", handler.extractJsonString(update, "guestNome"));
        assertEquals("Lovelace", handler.extractJsonString(update, "guestCognome"));
        assertEquals("ada@example.test", handler.extractJsonString(update, "guestEmail"));
        assertEquals("+39123456789", handler.extractJsonString(update, "guestTelefono"));
        assertEquals("AIRBNB", handler.extractJsonString(update, "source"));
        assertEquals(123.45, handler.extractJsonDouble(update, "pricePerNight"));
        assertEquals(20.25, handler.extractJsonDouble(update, "touristTax"));
        assertTrue(Boolean.TRUE.equals(handler.extractJsonBoolean(update, "allowAdminOverride")));
    }

    @Test
    void updateCanExplicitlyUnassignButMissingRoomKeepsCurrentAssignment() {
        JsonNode unassigned = BookingsHttpHandler.parseRequestJson("{\"roomId\":null}");
        JsonNode unchanged = BookingsHttpHandler.parseRequestJson("{\"checkInDate\":\"2030-06-01\"}");
        assertEquals(0, BookingsHttpHandler.requestedRoomId(unassigned, 7));
        assertEquals(7, BookingsHttpHandler.requestedRoomId(unchanged, 7));
        assertEquals(3, BookingsHttpHandler.requestedRoomId(BookingsHttpHandler.parseRequestJson("{\"room_id\":3}"), 7));
    }

    @Test
    void paymentLinkPostIsNotRoutedAsBookingCreationAndKeepsExistingRoomWhenOmitted() {
        Booking existing = new Booking(1, "BK-ABC123", 7, "Camera", 2,
            LocalDate.of(2030, 5, 1), LocalDate.of(2030, 5, 3), 2, 100, 204,
            "Ada", "Lovelace", "+39123456789", "ada@example.test", "18:00", "",
            "PENDING", null, 4.0);

        assertTrue(BookingsHttpHandler.isBookingCollectionPost("POST", false));
        assertFalse(BookingsHttpHandler.isBookingCollectionPost("POST", true));
        assertEquals(7, BookingsHttpHandler.resolveRoomId(null, existing));
        assertEquals(12, BookingsHttpHandler.resolveRoomId(12, existing));
    }

    @Test
    void routesArchiveAndPermanentDeletionSeparately() {
        assertTrue(BookingsHttpHandler.isSupportedBookingRequest("DELETE", true, new String[]{"", "api", "bookings", "BK-ABC123"}));
        assertTrue(BookingsHttpHandler.isSupportedBookingRequest("DELETE", true, new String[]{"", "api", "bookings", "BK-ABC123", "permanent"}));
        assertFalse(BookingsHttpHandler.isSupportedBookingRequest("DELETE", true, new String[]{"", "api", "bookings", "BK-ABC123", "unknown"}));
    }
}
