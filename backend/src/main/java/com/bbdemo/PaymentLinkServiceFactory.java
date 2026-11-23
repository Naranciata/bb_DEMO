package com.bbdemo;

public final class PaymentLinkServiceFactory {
    private PaymentLinkServiceFactory() {}

    public static PaymentLinkService fromEnvironment() {
        String provider = System.getenv().getOrDefault("PAYMENT_LINK_PROVIDER", "demo");
        if ("stripe".equalsIgnoreCase(provider)) {
            String secretKey = System.getenv("STRIPE_SECRET_KEY");
            if (secretKey == null || secretKey.isBlank()) throw new IllegalStateException("PAYMENT_LINK_PROVIDER=stripe richiede STRIPE_SECRET_KEY.");
            return new StripePaymentLinkService(secretKey);
        }
        return new DemoPaymentLinkService();
    }
}
