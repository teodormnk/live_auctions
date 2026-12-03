package com.auction.bidding.common;

public record Caller(Long userId, Role role) {
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLE_HEADER = "X-User-Role";

    public static Caller fromHeaders(String userId, String role) {
        if (userId == null || role == null) {
            throw HttpExceptions.unauthorized("Missing " + USER_ID_HEADER + " or " + USER_ROLE_HEADER + " header");
        }
        try {
            return new Caller(Long.valueOf(userId), Role.valueOf(role));
        } catch (IllegalArgumentException e) {
            throw HttpExceptions.unauthorized("Invalid " + USER_ID_HEADER + " or " + USER_ROLE_HEADER + " header");
        }
    }
}
