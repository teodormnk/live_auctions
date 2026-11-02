package com.auction.notification.common;

/**
 * The user making the request. Until auth-service exists the identity comes from plain
 * headers; later the Gateway will set the same headers after validating the JWT.
 */
public record Caller(Long userId, Role role) {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLE_HEADER = "X-User-Role";

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
