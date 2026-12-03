package com.auction.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.auction.notification.common.Caller;
import com.auction.notification.common.NotFoundException;
import com.auction.notification.common.Role;
import com.auction.notification.websocket.NotificationWebSocketHandler;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

    @Mock
    NotificationRepository repository;

    @Mock
    NotificationWebSocketHandler webSocket;

    NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, webSocket, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void savesAndPushesANewNotification() {
        when(repository.existsByDedupKey("K")).thenReturn(false);

        assertThat(service.notify(7L, NotificationType.OUTBID, 1L, "msg", "K")).isTrue();

        verify(repository).saveAndFlush(any(Notification.class));
        verify(webSocket).sendTo(eq(7L), any(Notification.class));
    }

    @Test
    void ignoresADuplicateEvent() {
        when(repository.existsByDedupKey("K")).thenReturn(true);

        assertThat(service.notify(7L, NotificationType.OUTBID, 1L, "msg", "K")).isFalse();

        verify(repository, never()).saveAndFlush(any());
        verify(webSocket, never()).sendTo(any(), any());
    }

    @Test
    void ignoresADuplicateSavedConcurrently() {
        when(repository.existsByDedupKey("K")).thenReturn(false);
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThat(service.notify(7L, NotificationType.OUTBID, 1L, "msg", "K")).isFalse();

        verify(webSocket, never()).sendTo(any(), any());
    }

    @Test
    void skipsWhenThereIsNoRecipient() {
        assertThat(service.notify(null, NotificationType.OUTBID, 1L, "msg", "K")).isFalse();
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void markReadOfAnotherUsersNotificationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndUserId(id, 8L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(new Caller(8L, Role.BUYER), id.toString()))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void markReadWithAnInvalidIdIsNotFound() {
        assertThatThrownBy(() -> service.markRead(new Caller(8L, Role.BUYER), "abc"))
                .isInstanceOf(NotFoundException.class);
    }
}
