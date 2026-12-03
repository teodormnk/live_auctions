package com.auction.apigateway.config;

import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;

@Component
public class IdentityHeaderFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var request = exchange.getRequest().mutate().headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Role");
        }).build();

        ServerWebExchange sanitizedExchange = exchange.mutate().request(request).build();

        return sanitizedExchange.getPrincipal().ofType(JwtAuthenticationToken.class).map(authentication -> {
                    var claims = authentication.getToken().getClaims();

                    Object userId = claims.get("user_id");
                    Object role = claims.get("role");

                    if (userId == null || role == null) {
                        return sanitizedExchange;
                    }

                    var authenticatedRequest = sanitizedExchange.getRequest().mutate().header("X-User-Id", String.valueOf(userId)).header("X-User-Role", String.valueOf(role)).build();

                    return sanitizedExchange.mutate().request(authenticatedRequest).build();
                }).defaultIfEmpty(sanitizedExchange).flatMap(chain::filter);
    }

    @Override
    public int getOrder() {
        return -10;
    }

}
