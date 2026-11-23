package com.auction.listing.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.ResponseError;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** The GraphQL contract that clients (Postman) rely on: fields, error classifications, headers. */
class AuctionGraphQlApiTest extends AbstractIntegrationTest {

    private static final String CREATE = """
            mutation($input: CreateAuctionInput!) {
              createAuction(input: $input) {
                id sellerId title description startPrice reservePrice minIncrement
                startTime endTime status currentPrice winnerId outcome createdAt
              }
            }
            """;
    private static final String CANCEL = "mutation($id: ID!) { cancelAuction(id: $id) { id status } }";
    private static final String GET = "query($id: ID!) { auction(id: $id) { id status } }";

    @Autowired
    MockMvc mockMvc;

    @Test
    void createReturnsTheNewScheduledAuction() {
        GraphQlTester.Response response = create(7L, "SELLER", validInput());

        response.path("createAuction.sellerId").entity(String.class).isEqualTo("7");
        response.path("createAuction.status").entity(String.class).isEqualTo("SCHEDULED");
        response.path("createAuction.startTime").entity(String.class).isEqualTo("2030-01-01T11:00:00Z");
        response.path("createAuction.winnerId").valueIsNull();
        response.path("createAuction.outcome").valueIsNull();
        assertThat(response.path("createAuction.startPrice").entity(BigDecimal.class).get()).isEqualByComparingTo("100");
        assertThat(response.path("createAuction.currentPrice").entity(BigDecimal.class).get()).isEqualByComparingTo("100");
    }

    @Test
    void listsAuctionsFilteredByStatus() {
        String id = createdId();
        String cancelled = createdId();
        graphQl(7L, "SELLER").document(CANCEL).variable("id", cancelled).execute();

        String query = "query($status: AuctionStatus) { auctions(status: $status) { id } }";
        graphQl(null, null).document(query).execute()
                .path("auctions[*].id").entityList(String.class).containsExactly(id, cancelled);
        graphQl(null, null).document(query).variable("status", "SCHEDULED").execute()
                .path("auctions[*].id").entityList(String.class).containsExactly(id);
    }

    @Test
    void ruleViolationsAreBadRequestWithFieldErrors() {
        Map<String, Object> input = validInput();
        input.put("startTime", "2029-12-31T10:00:00Z");   // in the past (now is T0)
        input.put("endTime", "2029-12-31T09:00:00Z");     // before startTime
        input.put("reservePrice", 50);                    // below startPrice

        ResponseError error = singleError(create(7L, "SELLER", input), "BAD_REQUEST");
        assertThat(fieldErrors(error)).containsOnlyKeys("startTime", "endTime", "reservePrice");
    }

    @Test
    void invalidFieldValuesAreBadRequestWithFieldErrors() {
        Map<String, Object> input = validInput();
        input.put("title", " ");
        input.put("startPrice", -5);
        input.put("minIncrement", "1.001");

        ResponseError error = singleError(create(7L, "SELLER", input), "BAD_REQUEST");
        assertThat(fieldErrors(error)).containsOnlyKeys("title", "startPrice", "minIncrement");
    }

    @Test
    void malformedDateIsRejectedBeforeReachingTheService() {
        Map<String, Object> input = validInput();
        input.put("startTime", "tomorrow");

        create(7L, "SELLER", input).errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.get(0).getMessage()).contains("DateTime");
        });
        assertThat(repository.count()).isZero();
    }

    @Test
    void onlySellersCanCreate() {
        singleError(create(3L, "BUYER", validInput()), "FORBIDDEN");
        assertThat(repository.count()).isZero();
    }

    @Test
    void missingOrInvalidIdentityHeadersAreUnauthorized() {
        singleError(create(null, null, validInput()), "UNAUTHORIZED");
        singleError(create(7L, null, validInput()), "UNAUTHORIZED");
        singleError(create(7L, "GUEST", validInput()), "UNAUTHORIZED");
        assertThat(repository.count()).isZero();
    }

    @Test
    void unknownAuctionIsNotFound() {
        GraphQlTester.Response response = graphQl(null, null).document(GET).variable("id", 999).execute();
        singleError(response, "NOT_FOUND");
        response.path("auction").valueIsNull();
    }

    @Test
    void nonNumericIdIsBadRequest() {
        singleError(graphQl(null, null).document(GET).variable("id", "abc").execute(), "BAD_REQUEST");
    }

    @Test
    void cancelChecksTheCallerAndTheStatus() {
        String id = createdId();

        singleError(graphQl(8L, "SELLER").document(CANCEL).variable("id", id).execute(), "FORBIDDEN");
        graphQl(7L, "SELLER").document(CANCEL).variable("id", id).execute()
                .path("cancelAuction.status").entity(String.class).isEqualTo("CANCELLED");
        singleError(graphQl(7L, "SELLER").document(CANCEL).variable("id", id).execute(), "CONFLICT");
    }

    /** One request over real HTTP: the configured path and the JSON shape a client sees. */
    @Test
    void servedOverHttpAtTheGatewayPath() throws Exception {
        mockMvc.perform(post("/api/auctions/graphql")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-User-Id", "3")
                        .header("X-User-Role", "BUYER")
                        .content("""
                                {"query": "mutation { createAuction(input: {title: \\"x\\", startPrice: 1, reservePrice: 1, minIncrement: 1, startTime: \\"2030-01-01T11:00:00Z\\", endTime: \\"2030-01-01T12:00:00Z\\"}) { id } }"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("FORBIDDEN"))
                .andExpect(jsonPath("$.errors[0].path[0]").value("createAuction"));
    }

    // --- helpers

    private GraphQlTester.Response create(Long userId, String role, Map<String, Object> input) {
        return graphQl(userId, role).document(CREATE).variable("input", input).execute();
    }

    private String createdId() {
        return create(7L, "SELLER", validInput()).path("createAuction.id").entity(String.class).get();
    }

    /** Starts 1 hour after T0 and lasts 1 hour. Mutable, so tests can break one field. */
    private static Map<String, Object> validInput() {
        Map<String, Object> input = new HashMap<>();
        input.put("title", "Vintage watch");
        input.put("startPrice", 100);
        input.put("reservePrice", 150);
        input.put("minIncrement", 5);
        input.put("startTime", "2030-01-01T11:00:00Z");
        input.put("endTime", "2030-01-01T12:00:00Z");
        return input;
    }

    private static ResponseError singleError(GraphQlTester.Response response, String classification) {
        ResponseError[] found = new ResponseError[1];
        response.errors().satisfy(errors -> {
            assertThat(errors).hasSize(1);
            assertThat(errors.get(0).getErrorType()).hasToString(classification);
            found[0] = errors.get(0);
        });
        return found[0];
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> fieldErrors(ResponseError error) {
        return (Map<String, String>) error.getExtensions().get("fieldErrors");
    }
}
