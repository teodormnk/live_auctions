package com.auction.listing.common;

import java.util.Map;

import org.springframework.http.HttpStatus;

import lombok.Getter;

@Getter
public class InvalidRequestException extends ApiException {

    private final Map<String, String> fieldErrors;

    public InvalidRequestException(Map<String, String> fieldErrors) {
        super(HttpStatus.BAD_REQUEST, "Validation failed");
        this.fieldErrors = fieldErrors;
    }
}
