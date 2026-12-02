package com.auction.notification.events;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.auction.notification.NotificationService;
import com.auction.notification.NotificationType;
import com.auction.notification.listing.ListingClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

/** The JSON below has the same shape as what listing-service / bidding-service publish. */
@ExtendWith(MockitoExtension.class)
class AuctionEventsListenerTest {

    @Mock
    NotificationService notifications;

    @Mock
    ListingClient listing;

    AuctionEventsListener listener;

    @BeforeEach
    void setUp() {
        JsonMapper mapper = JsonMapper.builder().findAndAddModules()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
        listener = new AuctionEventsListener(notifications, listing, mapper);
    }

    @Test
    void auctionActivatedNotifiesTheSeller() throws Exception {
        listener.onAuctionActivated("""
                {"auctionId":11,"sellerId":7,"title":"Ceas","startPrice":100.00,
                 "endTime":"2030-01-01T10:10:00Z","timestamp":"2030-01-01T10:00:00Z"}""");

        verify(notifications).notify(eq(7L), eq(NotificationType.AUCTION_STARTED), eq(11L), contains("Ceas"),
                eq("AUCTION_STARTED:11"));
    }

    @Test
    void soldAuctionNotifiesWinnerAndSeller() throws Exception {
        listener.onAuctionEnded("""
                {"auctionId":12,"sellerId":7,"title":"Ceas","outcome":"SOLD","winnerId":42,
                 "finalPrice":180.00,"timestamp":"2030-01-01T10:00:00Z"}""");

        verify(notifications).notify(eq(42L), eq(NotificationType.AUCTION_WON), eq(12L), contains("180.00"),
                eq("AUCTION_WON:12"));
        verify(notifications).notify(eq(7L), eq(NotificationType.AUCTION_SOLD), eq(12L), contains("42"),
                eq("AUCTION_SOLD:12"));
        verifyNoMoreInteractions(notifications);
    }

    @Test
    void auctionWithoutWinnerNotifiesOnlyTheSeller() throws Exception {
        listener.onAuctionEnded("""
                {"auctionId":13,"sellerId":7,"title":"Ceas","outcome":"NO_WINNER","winnerId":null,
                 "finalPrice":null,"timestamp":"2030-01-01T10:00:00Z"}""");

        verify(notifications).notify(eq(7L), eq(NotificationType.AUCTION_NO_WINNER), eq(13L), anyString(),
                eq("AUCTION_NO_WINNER:13"));
        verifyNoMoreInteractions(notifications);
    }

    @Test
    void outbidNotifiesThePreviousBidder() throws Exception {
        listener.onBidderOutbid("""
                {"auctionId":14,"bidderId":5,"newBidderId":6,"newAmount":150}""");

        verify(notifications).notify(eq(5L), eq(NotificationType.OUTBID), eq(14L), contains("150.00"),
                eq("OUTBID:14:5:6:150.00"));
    }

    @Test
    void bidPlacedNotifiesTheSellerFoundOverGrpc() throws Exception {
        when(listing.findSellerId(15L)).thenReturn(Optional.of(7L));

        listener.onBidPlaced("""
                {"auctionId":15,"bidderId":5,"amount":120.5,"timestamp":"2030-01-01T10:00:00Z"}""");

        verify(notifications).notify(eq(7L), eq(NotificationType.NEW_BID), eq(15L), contains("120.50"),
                eq("NEW_BID:15:5:120.50"));
    }

    @Test
    void bidPlacedIsSkippedWhenListingServiceDoesNotAnswer() throws Exception {
        when(listing.findSellerId(15L)).thenReturn(Optional.empty());

        listener.onBidPlaced("""
                {"auctionId":15,"bidderId":5,"amount":120.5,"timestamp":"2030-01-01T10:00:00Z"}""");

        verifyNoInteractions(notifications);
    }

    @Test
    void paymentPendingNotifiesPayerAndSeller() throws Exception {
        listener.onPaymentPending("""
                {"auctionId":12,"paymentId":"6f1c0a7e-0000-0000-0000-000000000001","payerId":42,"sellerId":7,
                 "amount":180,"currency":"ron","status":"PENDING","provider":"SIMULATED","failureReason":null,
                 "timestamp":"2030-01-01T10:00:00Z"}""");

        verify(notifications).notify(eq(42L), eq(NotificationType.PAYMENT_PENDING), eq(12L),
                contains("180.00 RON"), eq("PAYMENT_PENDING:12:payer"));
        verify(notifications).notify(eq(7L), eq(NotificationType.PAYMENT_PENDING), eq(12L), anyString(),
                eq("PAYMENT_PENDING:12:seller"));
        verifyNoMoreInteractions(notifications);
    }

    @Test
    void paymentCompletedTellsTheSellerToShip() throws Exception {
        listener.onPaymentCompleted("""
                {"auctionId":12,"payerId":42,"sellerId":7,"amount":180.00,"currency":"ron","status":"COMPLETED",
                 "timestamp":"2030-01-01T10:05:00Z"}""");

        verify(notifications).notify(eq(42L), eq(NotificationType.PAYMENT_COMPLETED), eq(12L), anyString(),
                eq("PAYMENT_COMPLETED:12:payer"));
        verify(notifications).notify(eq(7L), eq(NotificationType.PAYMENT_COMPLETED), eq(12L),
                contains("expedia"), eq("PAYMENT_COMPLETED:12:seller"));
    }

    @Test
    void paymentFailedNotifiesThePayerWithTheReason() throws Exception {
        listener.onPaymentFailed("""
                {"auctionId":12,"payerId":42,"sellerId":7,"amount":180.00,"currency":"ron","status":"FAILED",
                 "failureReason":"Your card was declined.","timestamp":"2030-01-01T10:05:00Z"}""");

        verify(notifications).notify(eq(42L), eq(NotificationType.PAYMENT_FAILED), eq(12L),
                contains("Your card was declined."), eq("PAYMENT_FAILED:12:2030-01-01T10:05:00Z"));
        verifyNoMoreInteractions(notifications);
    }

    @Test
    void malformedJsonIsRejected() {
        assertThatThrownBy(() -> listener.onAuctionEnded("not json"))
                .isInstanceOf(JsonProcessingException.class);
        verifyNoInteractions(notifications);
    }
}
