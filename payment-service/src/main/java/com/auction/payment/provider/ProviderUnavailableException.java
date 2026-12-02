package com.auction.payment.provider;

import org.springframework.http.HttpStatus;

import com.auction.payment.common.ApiException;

/** The payment provider could not be reached or rejected the request (not a card decline). */
public class ProviderUnavailableException extends ApiException {

    public ProviderUnavailableException(String message, Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, message);
        initCause(cause);
    }
}
