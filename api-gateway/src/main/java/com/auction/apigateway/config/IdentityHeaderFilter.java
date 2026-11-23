package com.auction.apigateway.config;

import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class IdentityHeaderFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        var request = exchange.getRequest().mutate().headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Role");
                }).build();

        ServerWebExchange sanitizedExchange = exchange.mutate().request(request).build();

        return sanitizedExchange.getPrincipal().cast(JwtAuthenticationToken.class).flatMap(authentication -> {
                    var claims = authentication.getToken().getClaims();

                    Object userId = claims.get("user_id");
                    Object role = claims.get("role");

                    if (userId == null || role == null) {
                        return chain.filter(sanitizedExchange);
                    }

                    var authenticatedRequest = sanitizedExchange.getRequest().mutate().header("X-User-Id", String.valueOf(userId)).header("X-User-Role", String.valueOf(role)).build();

                    return chain.filter(sanitizedExchange.mutate().request(authenticatedRequest).build());
                }).switchIfEmpty(chain.filter(sanitizedExchange));
    }

    @Override
    public int getOrder() {
        return -10;
    }

}
