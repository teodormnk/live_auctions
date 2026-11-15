package com.auction.listing.auction;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import com.auction.listing.auction.dto.CreateAuctionRequest;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** The field-level annotations on the request (checked by @Valid before AuctionValidator runs). */
class CreateAuctionRequestValidationTest {

    private static final ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    private static final Validator validator = factory.getValidator();

    private static final Instant START = Instant.parse("2030-01-01T10:00:00Z");
    private static final Instant END = START.plusSeconds(3600);

    @AfterAll
    static void close() {
        factory.close();
    }

    @Test
    void acceptsValidRequest() {
        assertThat(invalidFields(new CreateAuctionRequest("Watch", null,
                new BigDecimal("100"), new BigDecimal("150"), new BigDecimal("5"), START, END))).isEmpty();
    }

    @Test
    void rejectsMissingFields() {
        assertThat(invalidFields(new CreateAuctionRequest(" ", null, null, null, null, null, null)))
                .containsExactlyInAnyOrder("title", "startPrice", "reservePrice", "minIncrement",
                        "startTime", "endTime");
    }

    @Test
    void rejectsZeroOrNegativePrices() {
        assertThat(invalidFields(new CreateAuctionRequest("Watch", null,
                BigDecimal.ZERO, new BigDecimal("-1"), new BigDecimal("0"), START, END)))
                .containsExactlyInAnyOrder("startPrice", "reservePrice", "minIncrement");
    }

    @Test
    void rejectsMoreThanTwoDecimals() {
        assertThat(invalidFields(new CreateAuctionRequest("Watch", null,
                new BigDecimal("100.001"), new BigDecimal("150"), new BigDecimal("5"), START, END)))
                .containsExactly("startPrice");
    }

    @Test
    void rejectsTooLongTitle() {
        assertThat(invalidFields(new CreateAuctionRequest("x".repeat(201), null,
                new BigDecimal("100"), new BigDecimal("150"), new BigDecimal("5"), START, END)))
                .containsExactly("title");
    }

    private static Set<String> invalidFields(CreateAuctionRequest request) {
        return validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(Collectors.toSet());
    }
}
