package com.auction.payment.provider;

/** Outcome of a charge. providerRef is set in both cases; declineReason only when declined. */
public record ChargeResult(boolean succeeded, String providerRef, String declineReason) {

    public static ChargeResult succeeded(String providerRef) {
        return new ChargeResult(true, providerRef, null);
    }

    public static ChargeResult declined(String providerRef, String reason) {
        return new ChargeResult(false, providerRef, reason);
    }
}
