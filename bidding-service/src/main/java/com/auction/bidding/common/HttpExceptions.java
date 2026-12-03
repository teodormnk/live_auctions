package com.auction.bidding.common;

import org.springframework.http.HttpStatus;

class HttpException extends ApiException {
    HttpException(HttpStatus status, String message) {
        super(status, message);
    }
}

public final class HttpExceptions {
    public static ApiException badRequest(String message) {
        return new HttpException(HttpStatus.BAD_REQUEST, message);
    }

    public static ApiException unauthorized(String message) {
        return new HttpException(HttpStatus.UNAUTHORIZED, message);
    }

    public static ApiException forbidden(String message) {
        return new HttpException(HttpStatus.FORBIDDEN, message);
    }

    public static ApiException conflict(String message) {
        return new HttpException(HttpStatus.CONFLICT, message);
    }

    public static ApiException notFound(String message) {
        return new HttpException(HttpStatus.NOT_FOUND, message);
    }

    public static ApiException badGateway(String message) {
        return new HttpException(HttpStatus.BAD_GATEWAY, message);
    }
}
