package com.auction.notification.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketMessage;
import org.springframework.web.socket.WebSocketSession;

import com.auction.notification.Notification;
import com.auction.notification.NotificationType;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

class NotificationWebSocketHandlerTest {

    private final NotificationWebSocketHandler handler = new NotificationWebSocketHandler(
            JsonMapper.builder().findAndAddModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build());

    @Test
    void sendsOnlyToTheRecipientsConnections() throws Exception {
        WebSocketSession alice = session("a", 1L);
        WebSocketSession bob = session("b", 2L);
        handler.afterConnectionEstablished(alice);
        handler.afterConnectionEstablished(bob);

        handler.sendTo(1L, notification(1L));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<WebSocketMessage<?>> sent = ArgumentCaptor.forClass(WebSocketMessage.class);
        verify(alice).sendMessage(sent.capture());
        assertThat(((TextMessage) sent.getValue()).getPayload())
                .contains("\"type\":\"OUTBID\"")
                .contains("\"auctionId\":9")
                .contains("2030-01-01T10:00:00Z");
        verify(bob, never()).sendMessage(any());
    }

    @Test
    void forgetsClosedConnections() throws Exception {
        WebSocketSession alice = session("a", 1L);
        handler.afterConnectionEstablished(alice);
        handler.afterConnectionClosed(alice, CloseStatus.NORMAL);

        handler.sendTo(1L, notification(1L));

        assertThat(handler.openSessions(1L)).isZero();
        verify(alice, never()).sendMessage(any());
    }

    private static WebSocketSession session(String id, Long userId) {
        WebSocketSession session = mock(WebSocketSession.class);
        Map<String, Object> attributes = new HashMap<>();
        attributes.put(UserHandshakeInterceptor.USER_ID_ATTRIBUTE, userId);
        when(session.getId()).thenReturn(id);
        when(session.getAttributes()).thenReturn(attributes);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    private static Notification notification(Long userId) {
        return new Notification(userId, NotificationType.OUTBID, 9L, "msg", "K",
                Instant.parse("2030-01-01T10:00:00Z"));
    }
}
