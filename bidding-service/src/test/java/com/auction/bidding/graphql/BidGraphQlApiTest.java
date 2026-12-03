package com.auction.bidding.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.graphql.GraphQlTest;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.auction.bidding.bid.BidService;
import com.auction.bidding.bid.dto.HighestBidResponse;

@GraphQlTest(BidGraphQlController.class)
@Import({BidGraphQlScalarsConfig.class, BidGraphQlExceptionResolver.class})
class BidGraphQlApiTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private BidService bidService;

    @MockitoBean
    private Clock clock;

    @Test
    void highestBidQueryReturnsExactDecimalAmount() {
        when(bidService.highest(42L)).thenReturn(new HighestBidResponse(7L, new BigDecimal("180.00")));

        graphQlTester.document("""
                        query($auctionId: ID!) {
                            highestBid(auctionId: $auctionId) {
                                bidderId
                                amount
                            }
                        }
                        """)
                .variable("auctionId", "42")
                .execute()
                .path("highestBid.bidderId").entity(String.class).isEqualTo("7")
                .path("highestBid.amount").entity(BigDecimal.class).isEqualTo(new BigDecimal("180.00"));

        verify(bidService).highest(42L);
    }
}
