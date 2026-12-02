package com.auction.bidding.listing;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.List;

@Component
public class ListingClient {
    private static final String AUCTION_QUERY = """
            query AuctionForBid($id: ID!) {
                auction(id: $id) {
                    id
                    sellerId
                    status
                    startPrice
                    reservePrice
                    minIncrement
                    startTime
                    endTime
                    currentPrice
                }
            }
            """;

    private final RestClient restClient;

    private record GraphQlRequest(String query, Map<String, Object> variables) {}
    private record GraphQlResponse(Data data, List<GraphQlError> errors) {}
    private record Data(AuctionSnapshot auction) {}
    private record GraphQlError(String message) {}

    public ListingClient(RestClient.Builder builder, @Value("${listing.graphql.url}") String graphqlUrl) {
        this.restClient = builder.baseUrl(graphqlUrl).build();
    }

    public AuctionSnapshot getAuction(Long id) {
        GraphQlResponse response = restClient.post().contentType(org.springframework.http.MediaType.APPLICATION_JSON).body(new GraphQlRequest(AUCTION_QUERY, Map.of("id", String.valueOf(id)))).retrieve().body(GraphQlResponse.class);
        if (response == null) {
            throw new IllegalStateException("Listing GraphQL returned an empty response");
        }
        if (response.errors() != null && !response.errors().isEmpty()) {
            throw new IllegalStateException("Listing GraphQL error: " + response.errors().stream().map(GraphQlError::message).toList());
        }
        if (response.data() == null || response.data().auction() == null) {
            throw new IllegalStateException("Listing GraphQL returned no auction for id " + id);
        }
        return response.data().auction();
    }
}