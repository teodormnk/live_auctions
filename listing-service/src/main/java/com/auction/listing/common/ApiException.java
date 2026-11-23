package com.auction.listing.common;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/**
 * Base class for expected errors. The status says which kind of error it is; the GraphQL layer
 * turns it into the error classification (BAD_REQUEST, FORBIDDEN, NOT_FOUND, ...).
 */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
