package com.auction.authservice.auth;

public record TokenResponse(
        String token,
        String tokenType,
        long expiresIn
) {

}
