package com.auction.notification.common;

/**
 * The user making the request. The API Gateway validates the JWT and passes the identity on
 * as the headers X-User-Id and X-User-Role (it removes any such headers the client sent).
 */
public record Caller(Long userId, Role role) {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLE_HEADER = "X-User-Role";

    /** Builds the caller from the raw header values; null means the header was missing. */
    public static Caller fromHeaders(String userId, String role) {
        if (userId == null || role == null) {
            throw new UnauthorizedException("Missing " + USER_ID_HEADER + " or " + USER_ROLE_HEADER + " header");
        }
        try {
            return new Caller(Long.valueOf(userId), Role.valueOf(role));
        } catch (IllegalArgumentException e) {
            throw new UnauthorizedException("Invalid " + USER_ID_HEADER + " or " + USER_ROLE_HEADER + " header");
        }
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
