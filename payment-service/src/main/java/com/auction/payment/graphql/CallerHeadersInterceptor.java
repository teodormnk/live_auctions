package com.auction.payment.graphql;

import java.util.HashMap;
import java.util.Map;

import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.stereotype.Component;

import com.auction.payment.common.Caller;

import reactor.core.publisher.Mono;

/**
 * Copies the identity headers into the GraphQL context, where the controller reads them with
 * {@code @ContextValue} (same approach as listing-service and notification-service).
 */
@Component
public class CallerHeadersInterceptor implements WebGraphQlInterceptor {

    public static final String USER_ID = "userId";
    public static final String USER_ROLE = "userRole";

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        Map<String, Object> values = new HashMap<>();
        putIfPresent(values, USER_ID, request.getHeaders().getFirst(Caller.USER_ID_HEADER));
        putIfPresent(values, USER_ROLE, request.getHeaders().getFirst(Caller.USER_ROLE_HEADER));

        request.configureExecutionInput((input, builder) -> builder.graphQLContext(values).build());
        return chain.next(request);
    }

    private static void putIfPresent(Map<String, Object> values, String key, String value) {
        if (value != null) {
            values.put(key, value);
        }
    }
}
