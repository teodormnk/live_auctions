package com.auction.payment.payment;

public enum PaymentStatus {
    /** Created when the auction was SOLD; waiting for the winner to pay. */
    PENDING,
    /** The provider confirmed the charge. Final. */
    COMPLETED,
    /** The last attempt was declined; the winner can try again. */
    FAILED
}
