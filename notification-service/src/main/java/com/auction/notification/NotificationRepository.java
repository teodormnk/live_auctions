package com.auction.notification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    List<Notification> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable page);

    List<Notification> findByUserIdAndReadFalseOrderByCreatedAtDesc(Long userId, Pageable page);

    long countByUserIdAndReadFalse(Long userId);

    Optional<Notification> findByIdAndUserId(UUID id, Long userId);

    boolean existsByDedupKey(String dedupKey);

    @Modifying
    @Query("update Notification n set n.read = true where n.userId = :userId and n.read = false")
    int markAllRead(@Param("userId") Long userId);
}
