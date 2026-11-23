package com.bbdemo;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Generates a clearly non-payable demonstration URL. */
public final class DemoPaymentLinkService implements PaymentLinkService {
    @Override
    public PaymentLinkResult createPaymentLink(Booking booking) {
        if (booking == null || booking.totalPrice() < 0 || !Double.isFinite(booking.totalPrice())) {
            throw new IllegalArgumentException("Importo della prenotazione non valido.");
        }
        BigDecimal amount = BigDecimal.valueOf(booking.totalPrice()).setScale(2, RoundingMode.HALF_UP);
        String code = URLEncoder.encode(booking.bookingCode(), StandardCharsets.UTF_8);
        String token = UUID.randomUUID().toString();
        String url = "https://payments.example.test/demo/" + code + "/" + token + "?amount=" + amount.toPlainString() + "&currency=EUR";
        return new PaymentLinkResult(url, amount.doubleValue(), "EUR");
    }
}
