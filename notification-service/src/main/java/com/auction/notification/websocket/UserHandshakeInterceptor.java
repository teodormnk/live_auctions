package com.auction.notification.websocket;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import com.auction.notification.common.Caller;
import com.auction.notification.common.UnauthorizedException;

/**
 * Accepts the WebSocket handshake only with the identity headers that the API Gateway sets from
 * the JWT (in Postman: a WebSocket request to ws://localhost:8080/ws/notifications with the header
 * Authorization: Bearer &lt;token&gt;). Without them the handshake is answered with 401.
 */
public class UserHandshakeInterceptor implements HandshakeInterceptor {

    static final String USER_ID_ATTRIBUTE = "userId";

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        try {
            Caller caller = Caller.fromHeaders(request.getHeaders().getFirst(Caller.USER_ID_HEADER),
                    request.getHeaders().getFirst(Caller.USER_ROLE_HEADER));
            attributes.put(USER_ID_ATTRIBUTE, caller.userId());
            return true;
        } catch (UnauthorizedException e) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // nothing to do
    }
}
