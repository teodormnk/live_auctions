package com.auction.notification.websocket;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.auction.notification.Notification;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Plain WebSocket at /ws/notifications (no STOMP, so Postman can connect to it).
 * Each connection belongs to the user from the handshake (see UserHandshakeInterceptor),
 * and a notification is sent only to that user's connections.
 * Sessions live in memory: with several instances a user only gets pushes from the instance
 * they are connected to; GraphQL myNotifications always has the full list.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    // Sending on one session from two threads at once is not allowed; the decorator queues messages
    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int BUFFER_SIZE_LIMIT = 512 * 1024;

    private final Map<Long, Set<WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = userId(session);
        WebSocketSession safe = new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT);
        sessionsByUser.computeIfAbsent(userId, id -> ConcurrentHashMap.newKeySet()).add(safe);
        log.info("WebSocket opened for user {} ({})", userId, session.getId());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = userId(session);
        sessionsByUser.computeIfPresent(userId, (id, sessions) -> {
            sessions.removeIf(s -> s.getId().equals(session.getId()));
            return sessions.isEmpty() ? null : sessions;
        });
        log.info("WebSocket closed for user {} ({}): {}", userId, session.getId(), status);
    }

    /** Sends the notification as JSON to every open connection of the user. Never throws. */
    public void sendTo(Long userId, Notification notification) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        TextMessage message;
        try {
            message = new TextMessage(objectMapper.writeValueAsString(NotificationMessage.from(notification)));
        } catch (JsonProcessingException e) {
            log.error("Could not serialize notification {}", notification.getId(), e);
            return;
        }
        for (WebSocketSession session : sessions) {
            try {
                if (session.isOpen()) {
                    session.sendMessage(message);
                }
            } catch (IOException | RuntimeException e) {
                log.warn("Could not push notification to user {} ({})", userId, session.getId(), e);
            }
        }
    }

    int openSessions(Long userId) {
        Set<WebSocketSession> sessions = sessionsByUser.get(userId);
        return sessions == null ? 0 : sessions.size();
    }

    private static Long userId(WebSocketSession session) {
        return (Long) session.getAttributes().get(UserHandshakeInterceptor.USER_ID_ATTRIBUTE);
    }
}
