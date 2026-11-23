package com.bbdemo;

/** Backend boundary for payment providers; implementations must never expose provider secrets to clients. */
public interface PaymentLinkService {
    PaymentLinkResult createPaymentLink(Booking booking);
}

record PaymentLinkResult(String paymentUrl, double amount, String currency) {}
