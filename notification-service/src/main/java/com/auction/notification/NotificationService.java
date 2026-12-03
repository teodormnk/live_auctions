package com.auction.notification;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.auction.notification.common.Caller;
import com.auction.notification.common.NotFoundException;
import com.auction.notification.websocket.NotificationWebSocketHandler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    static final int MAX_LIMIT = 100;

    private final NotificationRepository repository;
    private final NotificationWebSocketHandler webSocket;
    private final Clock clock;

    /**
     * Saves a notification and pushes it to the user's open WebSocket connections.
     * dedupKey identifies the event: a redelivered Kafka message with the same key is ignored.
     *
     * @return false when the notification already existed
     */
    public boolean notify(Long userId, NotificationType type, Long auctionId, String message, String dedupKey) {
        if (userId == null) {
            log.warn("Skipping {} for auction {}: no recipient", type, auctionId);
            return false;
        }
        if (repository.existsByDedupKey(dedupKey)) {
            log.info("Duplicate event ignored: {}", dedupKey);
            return false;
        }
        Notification notification = new Notification(userId, type, auctionId, message, dedupKey, clock.instant());
        try {
            repository.saveAndFlush(notification);
        } catch (DataIntegrityViolationException e) {
            // Two consumers handled the same event at the same moment; the other one saved it
            log.info("Duplicate event ignored (concurrent): {}", dedupKey);
            return false;
        }
        log.info("Notification {} for user {}: {}", type, userId, message);
        webSocket.sendTo(userId, notification);
        return true;
    }

    @Transactional(readOnly = true)
    public List<Notification> findForCaller(Caller caller, boolean unreadOnly, int limit) {
        PageRequest page = PageRequest.of(0, Math.clamp(limit, 1, MAX_LIMIT));
        return unreadOnly
                ? repository.findByUserIdAndReadFalseOrderByCreatedAtDesc(caller.userId(), page)
                : repository.findByUserIdOrderByCreatedAtDesc(caller.userId(), page);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Caller caller) {
        return repository.countByUserIdAndReadFalse(caller.userId());
    }

    /** Another user's notification is reported as not found, so ids can't be probed. */
    @Transactional
    public Notification markRead(Caller caller, String id) {
        Notification notification = parseId(id)
                .flatMap(uuid -> repository.findByIdAndUserId(uuid, caller.userId()))
                .orElseThrow(() -> new NotFoundException("Notification " + id + " not found"));
        notification.setRead(true);
        return notification;
    }

    @Transactional
    public int markAllRead(Caller caller) {
        return repository.markAllRead(caller.userId());
    }

    private static Optional<UUID> parseId(String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
