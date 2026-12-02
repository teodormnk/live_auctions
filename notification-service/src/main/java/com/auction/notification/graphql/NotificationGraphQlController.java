package com.auction.notification.graphql;

import java.util.List;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import com.auction.notification.Notification;
import com.auction.notification.NotificationService;
import com.auction.notification.common.Caller;

import lombok.RequiredArgsConstructor;

/** GraphQL API at /api/notifications/graphql (schema: resources/graphql/notification.graphqls). */
@Controller
@RequiredArgsConstructor
public class NotificationGraphQlController {

    private final NotificationService service;

    @QueryMapping
    public List<Notification> myNotifications(@Argument Boolean unreadOnly, @Argument Integer limit,
                                              @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                                              @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.findForCaller(Caller.fromHeaders(userId, role), Boolean.TRUE.equals(unreadOnly),
                limit == null ? 50 : limit);
    }

    @QueryMapping
    public long unreadCount(@ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                            @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.unreadCount(Caller.fromHeaders(userId, role));
    }

    @MutationMapping
    public Notification markNotificationRead(@Argument String id,
                                             @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                                             @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.markRead(Caller.fromHeaders(userId, role), id);
    }

    @MutationMapping
    public int markAllNotificationsRead(@ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
                                        @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return service.markAllRead(Caller.fromHeaders(userId, role));
    }
}
