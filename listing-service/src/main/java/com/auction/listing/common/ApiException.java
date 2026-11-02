package com.auction.listing.common;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** Base class for errors that map directly to an HTTP status. */
@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    protected ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
