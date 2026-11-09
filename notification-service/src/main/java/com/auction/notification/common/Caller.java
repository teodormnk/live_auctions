package com.auction.notification.common;


public record Caller(Long userId, Role role) {

    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLE_HEADER = "X-User-Role";

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
