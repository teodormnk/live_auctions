package com.auction.notification;

public enum NotificationType {
    /** To the seller: the auction went SCHEDULED -> ACTIVE. */
    AUCTION_STARTED,
    /** To the seller: someone bid on their auction. */
    NEW_BID,
    /** To a bidder: someone bid more than them. */
    OUTBID,
    /** To the winner of an auction. */
    AUCTION_WON,
    /** To the seller: the auction ended with a winner. */
    AUCTION_SOLD,
    /** To the seller: the auction ended without a winner (no bids or reserve not met). */
    AUCTION_NO_WINNER,
    /** Reserved for payment-service events. */
    PAYMENT_PENDING,
    PAYMENT_COMPLETED,
    PAYMENT_FAILED
}
