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
}
