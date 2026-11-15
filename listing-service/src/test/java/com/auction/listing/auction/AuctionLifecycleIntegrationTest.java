package com.auction.listing.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.auction.listing.bidding.HighestBid;
import com.auction.listing.events.AuctionActivated;
import com.auction.listing.events.AuctionEnded;
import com.jayway.jsonpath.JsonPath;

class AuctionLifecycleIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void auctionGoesFromScheduledToActiveToEndedWithWinner() throws Exception {
        // Created through the API: starts in 1 minute, ends 10 minutes later, reserve price 150
        long id = createAuction("""
                {"title": "Vintage watch", "startPrice": 100, "reservePrice": 150, "minIncrement": 5,
                 "startTime": "2030-01-01T10:01:00Z", "endTime": "2030-01-01T10:11:00Z"}
                """);
        getAuction(id).andExpect(jsonPath("$.status").value("SCHEDULED"));

        // One second before the start nothing happens
        clock.set(T0.plus(Duration.ofSeconds(59)));
        assertThat(lifecycleService.activateDueAuctions()).isZero();

        clock.set(T0.plus(Duration.ofMinutes(1)));
        assertThat(lifecycleService.activateDueAuctions()).isEqualTo(1);
        getAuction(id).andExpect(jsonPath("$.status").value("ACTIVE"));

        ArgumentCaptor<AuctionActivated> activated = ArgumentCaptor.forClass(AuctionActivated.class);
        verify(eventPublisher).publish(activated.capture());
        assertThat(activated.getValue().auctionId()).isEqualTo(id);

        // Not over yet one second before the end
        clock.set(T0.plus(Duration.ofMinutes(11)).minusSeconds(1));
        assertThat(lifecycleService.closeDueAuctions()).isZero();

        when(biddingClient.findHighestBid(id)).thenReturn(Optional.of(new HighestBid(42L, new BigDecimal("180.00"))));
        clock.set(T0.plus(Duration.ofMinutes(11)));
        assertThat(lifecycleService.closeDueAuctions()).isEqualTo(1);

        getAuction(id)
                .andExpect(jsonPath("$.status").value("ENDED"))
                .andExpect(jsonPath("$.outcome").value("SOLD"))
                .andExpect(jsonPath("$.winnerId").value(42))
                .andExpect(jsonPath("$.currentPrice").value(180.0));

        ArgumentCaptor<AuctionEnded> ended = ArgumentCaptor.forClass(AuctionEnded.class);
        verify(eventPublisher).publish(ended.capture());
        assertThat(ended.getValue().winnerId()).isEqualTo(42L);
        assertThat(ended.getValue().finalPrice()).isEqualByComparingTo("180.00");

        // Later runs leave the ended auction alone and send no more events
        clock.advance(Duration.ofMinutes(5));
        assertThat(lifecycleService.activateDueAuctions()).isZero();
        assertThat(lifecycleService.closeDueAuctions()).isZero();
        verify(eventPublisher, times(1)).publish(any(AuctionActivated.class));
        verify(eventPublisher, times(1)).publish(any(AuctionEnded.class));
    }

    private long createAuction(String json) throws Exception {
        String body = mockMvc.perform(post("/api/auctions")
                        .header("X-User-Id", "7")
                        .header("X-User-Role", "SELLER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions getAuction(long id) throws Exception {
        return mockMvc.perform(get("/api/auctions/{id}", id)).andExpect(status().isOk());
    }
}
