package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PaymentLinkServiceTest {
    @Test
    void demoLinkUsesTotalIncludingTouristTax() {
        Booking booking = new Booking(1, "BK-ABC123", 2, "Suite", 2,
            LocalDate.of(2030, 6, 10), LocalDate.of(2030, 6, 12), 2,
            100.0, 204.0, "Ada", "Lovelace", "+393331234567", "ada@example.test",
            "17:00", "", "PENDING", null, 4.0);

        PaymentLinkResult result = new DemoPaymentLinkService().createPaymentLink(booking);

        assertTrue(result.paymentUrl().startsWith("https://payments.example.test/demo/BK-ABC123/"));
        assertTrue(result.paymentUrl().contains("amount=204.00"));
        assertEquals(204.0, result.amount());
        assertEquals("EUR", result.currency());
    }
}
