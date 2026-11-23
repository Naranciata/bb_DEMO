package com.bbdemo;

/** Placeholder adapter for a future Stripe SDK integration. The secret remains server-side. */
public final class StripePaymentLinkService implements PaymentLinkService {
    private final String secretKey;

    public StripePaymentLinkService(String secretKey) {
        if (secretKey == null || secretKey.isBlank()) throw new IllegalArgumentException("STRIPE_SECRET_KEY è obbligatoria.");
        this.secretKey = secretKey;
    }

    @Override
    public PaymentLinkResult createPaymentLink(Booking booking) {
        // Replace this boundary with Stripe's server-side SDK when real payments are enabled.
        throw new UnsupportedOperationException("L'integrazione Stripe reale non è ancora configurata.");
    }

    String configuredSecretKey() { return secretKey; }
}
