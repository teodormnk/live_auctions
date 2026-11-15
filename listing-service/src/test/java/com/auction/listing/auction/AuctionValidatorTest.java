package com.auction.listing.auction;

import static com.auction.listing.auction.AuctionFixtures.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.auction.listing.auction.dto.CreateAuctionRequest;
import com.auction.listing.common.InvalidRequestException;

class AuctionValidatorTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

    private final AuctionValidator validator = new AuctionValidator(Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void acceptsValidRequest() {
        assertValid(request(NOW.plusSeconds(60), NOW.plusSeconds(3600), "100", "150"));
    }

    @Test
    void acceptsStartTimeExactlyNow() {
        assertValid(request(NOW, NOW.plusSeconds(3600), "100", "150"));
    }

    @Test
    void acceptsReservePriceEqualToStartPrice() {
        assertValid(request(NOW.plusSeconds(60), NOW.plusSeconds(3600), "100", "100"));
    }

    @Test
    void rejectsStartTimeInThePast() {
        assertRejected(request(NOW.minusSeconds(1), NOW.plusSeconds(3600), "100", "150"), "startTime");
    }

    @Test
    void rejectsEndTimeBeforeStartTime() {
        assertRejected(request(NOW.plusSeconds(3600), NOW.plusSeconds(60), "100", "150"), "endTime");
    }

    @Test
    void rejectsEndTimeEqualToStartTime() {
        assertRejected(request(NOW.plusSeconds(60), NOW.plusSeconds(60), "100", "150"), "endTime");
    }

    @Test
    void rejectsReservePriceBelowStartPrice() {
        assertRejected(request(NOW.plusSeconds(60), NOW.plusSeconds(3600), "100", "99.99"), "reservePrice");
    }

    @Test
    void reportsAllProblemsAtOnce() {
        assertRejected(request(NOW.minusSeconds(60), NOW.minusSeconds(120), "100", "50"),
                "startTime", "endTime", "reservePrice");
    }

    private void assertValid(CreateAuctionRequest request) {
        assertThatCode(() -> validator.validateNew(request)).doesNotThrowAnyException();
    }

    private void assertRejected(CreateAuctionRequest request, String... fields) {
        assertThatThrownBy(() -> validator.validateNew(request))
                .isInstanceOfSatisfying(InvalidRequestException.class,
                        e -> assertThat(e.getFieldErrors()).containsOnlyKeys(fields));
    }
}
