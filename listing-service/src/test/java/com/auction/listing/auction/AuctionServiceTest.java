package com.auction.listing.auction;

import static com.auction.listing.auction.AuctionFixtures.SELLER_ID;
import static com.auction.listing.auction.AuctionFixtures.auction;
import static com.auction.listing.auction.AuctionFixtures.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.auction.listing.auction.dto.AuctionResponse;
import com.auction.listing.common.Caller;
import com.auction.listing.common.ConflictException;
import com.auction.listing.common.ForbiddenException;
import com.auction.listing.common.InvalidRequestException;
import com.auction.listing.common.NotFoundException;
import com.auction.listing.common.Role;

/** Creating, reading and listing auctions, and who may cancel them in which status. */
@ExtendWith(MockitoExtension.class)
class AuctionServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final Long AUCTION_ID = 1L;

    private static final Caller SELLER = new Caller(SELLER_ID, Role.SELLER);
    private static final Caller OTHER_SELLER = new Caller(99L, Role.SELLER);
    private static final Caller ADMIN = new Caller(500L, Role.ADMIN);

    @Mock
    private AuctionRepository repository;

    private AuctionService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new AuctionService(repository, new AuctionValidator(clock), clock);
    }

    @Test
    void onlySellersCanCreateAuctions() {
        var request = request(NOW.plusSeconds(60), NOW.plusSeconds(3600), "100", "150");

        assertThatThrownBy(() -> service.create(request, new Caller(3L, Role.BUYER)))
                .isInstanceOf(ForbiddenException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void createSavesAScheduledAuctionForTheSeller() {
        when(repository.save(any(Auction.class))).thenAnswer(invocation -> {
            Auction saved = invocation.getArgument(0);
            saved.setId(AUCTION_ID);   // what the database would assign
            return saved;
        });

        AuctionResponse created = service.create(
                request(NOW.plusSeconds(60), NOW.plusSeconds(3600), "100", "150"), SELLER);

        assertThat(created.id()).isEqualTo(AUCTION_ID);
        assertThat(created.sellerId()).isEqualTo(SELLER_ID);
        assertThat(created.status()).isEqualTo(AuctionStatus.SCHEDULED);
        assertThat(created.startTime()).isEqualTo(NOW.plusSeconds(60));
        assertThat(created.endTime()).isEqualTo(NOW.plusSeconds(3600));
        assertThat(created.createdAt()).isEqualTo(NOW);
        assertThat(created.winnerId()).isNull();
        assertThat(created.outcome()).isNull();
        // Money is stored with 2 decimals, and the current price starts at the start price
        assertThat(created.startPrice()).isEqualTo(new BigDecimal("100.00"));
        assertThat(created.reservePrice()).isEqualTo(new BigDecimal("150.00"));
        assertThat(created.minIncrement()).isEqualTo(new BigDecimal("5.00"));
        assertThat(created.currentPrice()).isEqualTo(new BigDecimal("100.00"));
    }

    @Test
    void invalidAuctionIsRejectedBeforeSaving() {
        var startsInThePast = request(NOW.minusSeconds(60), NOW.plusSeconds(3600), "100", "150");

        assertThatThrownBy(() -> service.create(startsInThePast, SELLER)).isInstanceOf(InvalidRequestException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void getReturnsTheAuction() {
        givenAuction(AuctionStatus.ACTIVE);

        AuctionResponse found = service.get(AUCTION_ID);

        assertThat(found.id()).isEqualTo(AUCTION_ID);
        assertThat(found.status()).isEqualTo(AuctionStatus.ACTIVE);
    }

    @Test
    void getUnknownAuctionIsNotFound() {
        when(repository.findById(AUCTION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(AUCTION_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessageContaining(String.valueOf(AUCTION_ID));
    }

    @Test
    void listWithoutStatusReturnsAllAuctions() {
        when(repository.findAllByOrderByStartTimeAsc()).thenReturn(List.of(
                auction(1L, AuctionStatus.SCHEDULED, NOW, NOW.plusSeconds(60)),
                auction(2L, AuctionStatus.ENDED, NOW, NOW.plusSeconds(60))));

        assertThat(service.list(null)).extracting(AuctionResponse::id).containsExactly(1L, 2L);
    }

    @Test
    void listWithStatusOnlyAsksForThatStatus() {
        when(repository.findByStatusOrderByStartTimeAsc(AuctionStatus.ACTIVE))
                .thenReturn(List.of(auction(3L, AuctionStatus.ACTIVE, NOW, NOW.plusSeconds(60))));

        assertThat(service.list(AuctionStatus.ACTIVE)).extracting(AuctionResponse::status)
                .containsExactly(AuctionStatus.ACTIVE);
        verify(repository, never()).findAllByOrderByStartTimeAsc();
    }

    @Test
    void sellerCanCancelOwnScheduledAuction() {
        givenAuction(AuctionStatus.SCHEDULED);
        when(repository.updateStatus(AUCTION_ID, AuctionStatus.SCHEDULED, AuctionStatus.CANCELLED)).thenReturn(1);

        assertThatCode(() -> service.cancel(AUCTION_ID, SELLER)).doesNotThrowAnyException();
    }

    @Test
    void otherSellerCannotCancel() {
        givenAuction(AuctionStatus.SCHEDULED);

        assertThatThrownBy(() -> service.cancel(AUCTION_ID, OTHER_SELLER)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).updateStatus(any(), any(), any());
    }

    @Test
    void sellerCannotCancelActiveAuction() {
        givenAuction(AuctionStatus.ACTIVE);

        assertThatThrownBy(() -> service.cancel(AUCTION_ID, SELLER)).isInstanceOf(ForbiddenException.class);
        verify(repository, never()).updateStatus(any(), any(), any());
    }

    @Test
    void adminCanCancelActiveAuction() {
        givenAuction(AuctionStatus.ACTIVE);
        when(repository.updateStatus(AUCTION_ID, AuctionStatus.ACTIVE, AuctionStatus.CANCELLED)).thenReturn(1);

        assertThatCode(() -> service.cancel(AUCTION_ID, ADMIN)).doesNotThrowAnyException();
    }

    @Test
    void endedAuctionCannotBeCancelled() {
        givenAuction(AuctionStatus.ENDED);

        assertThatThrownBy(() -> service.cancel(AUCTION_ID, ADMIN)).isInstanceOf(ConflictException.class);
    }

    @Test
    void cancelledAuctionCannotBeCancelledAgain() {
        givenAuction(AuctionStatus.CANCELLED);

        assertThatThrownBy(() -> service.cancel(AUCTION_ID, SELLER)).isInstanceOf(ConflictException.class);
    }

    @Test
    void cancelFailsIfSchedulerChangedTheStatusFirst() {
        givenAuction(AuctionStatus.SCHEDULED);
        when(repository.updateStatus(AUCTION_ID, AuctionStatus.SCHEDULED, AuctionStatus.CANCELLED)).thenReturn(0);

        assertThatThrownBy(() -> service.cancel(AUCTION_ID, SELLER)).isInstanceOf(ConflictException.class);
    }

    @Test
    void unknownAuctionIsNotFound() {
        when(repository.findById(AUCTION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cancel(AUCTION_ID, ADMIN)).isInstanceOf(NotFoundException.class);
    }

    private void givenAuction(AuctionStatus status) {
        when(repository.findById(AUCTION_ID))
                .thenReturn(Optional.of(auction(AUCTION_ID, status, NOW, NOW.plusSeconds(3600))));
    }
}
