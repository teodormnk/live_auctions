package com.auction.apigateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

public class IdentityHeaderFilterTest {
    private final IdentityHeaderFilter filter = new IdentityHeaderFilter();

    @Test
    void removesClientIdentityHeadersWhenRequestHasNoJwt() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/bids").header("X-User-Id", "999").header("X-User-Role", "ADMIN").build());
        var calls = new AtomicInteger();
        var forwarded = new AtomicReference<ServerWebExchange>();
        GatewayFilterChain chain = next -> {
            calls.incrementAndGet();
            forwarded.set(next);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(calls).hasValue(1);
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id")).isNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Role")).isNull();
    }

    @Test
    void replacesClientIdentityHeadersWithJwtClaims() {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .claim("user_id", 42)
                .claim("role", "BUYER")
                .build();
        var exchange = MockServerWebExchange.builder(MockServerHttpRequest.get("/api/bids").header("X-User-Id", "999").header("X-User-Role", "ADMIN").build()).principal(new JwtAuthenticationToken(jwt)).build();
        var calls = new AtomicInteger();
        var forwarded = new AtomicReference<ServerWebExchange>();
        GatewayFilterChain chain = next -> {
            calls.incrementAndGet();
            forwarded.set(next);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(calls).hasValue(1);
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id")).isEqualTo("42");
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Role")).isEqualTo("BUYER");
    }

    @Test
    void removesClientIdentityHeadersWhenJwtClaimsAreIncomplete() {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .claim("user_id", 42)
                .build();
        var exchange = MockServerWebExchange.builder(MockServerHttpRequest.get("/api/bids").header("X-User-Id", "999").header("X-User-Role", "ADMIN").build())
                .principal(new JwtAuthenticationToken(jwt))
                .build();
        var calls = new AtomicInteger();
        var forwarded = new AtomicReference<ServerWebExchange>();
        GatewayFilterChain chain = next -> {
            calls.incrementAndGet();
            forwarded.set(next);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(calls).hasValue(1);
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Id")).isNull();
        assertThat(forwarded.get().getRequest().getHeaders().getFirst("X-User-Role")).isNull();
    }

    @Test
    void hasHighPriority() {
        assertThat(filter.getOrder()).isEqualTo(-10);
    }
}
