package com.auction.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.graphql.execution.ErrorType;

/** The GraphQL contract that Postman relies on. */
class NotificationGraphQlApiTest extends AbstractIntegrationTest {

    private static final String LIST = """
            query($unreadOnly: Boolean) {
              myNotifications(unreadOnly: $unreadOnly) { id type auctionId message read createdAt }
            }""";

    @Test
    void listsOnlyTheCallersNotificationsNewestFirst() {
        save(7L, "A", "2030-01-01T10:00:00Z");
        save(7L, "B", "2030-01-01T11:00:00Z");
        save(8L, "C", "2030-01-01T12:00:00Z");

        graphQl(7L, "BUYER").document(LIST).execute()
                .path("myNotifications[*].message").entityList(String.class).containsExactly("msg B", "msg A");
    }

    @Test
    void returnsAllFields() {
        save(7L, "A", "2030-01-01T10:00:00Z");

        var response = graphQl(7L, "BUYER").document(LIST).execute();
        response.path("myNotifications[0].type").entity(String.class).isEqualTo("OUTBID");
        response.path("myNotifications[0].auctionId").entity(String.class).isEqualTo("9");
        response.path("myNotifications[0].read").entity(Boolean.class).isEqualTo(false);
        response.path("myNotifications[0].createdAt").entity(String.class).isEqualTo("2030-01-01T10:00:00Z");
    }

    @Test
    void marksOneAndAllAsRead() {
        Notification first = save(7L, "A", "2030-01-01T10:00:00Z");
        save(7L, "B", "2030-01-01T11:00:00Z");
        save(7L, "C", "2030-01-01T12:00:00Z");

        graphQl(7L, "BUYER").document("mutation($id: ID!) { markNotificationRead(id: $id) { id read } }")
                .variable("id", first.getId().toString()).execute()
                .path("markNotificationRead.read").entity(Boolean.class).isEqualTo(true);

        graphQl(7L, "BUYER").document("{ unreadCount }").execute()
                .path("unreadCount").entity(Integer.class).isEqualTo(2);
        graphQl(7L, "BUYER").document(LIST).variable("unreadOnly", true).execute()
                .path("myNotifications[*].message").entityList(String.class).containsExactly("msg C", "msg B");

        graphQl(7L, "BUYER").document("mutation { markAllNotificationsRead }").execute()
                .path("markAllNotificationsRead").entity(Integer.class).isEqualTo(2);
        graphQl(7L, "BUYER").document("{ unreadCount }").execute()
                .path("unreadCount").entity(Integer.class).isEqualTo(0);
    }

    @Test
    void cannotMarkAnotherUsersNotification() {
        Notification bobs = save(8L, "A", "2030-01-01T10:00:00Z");

        graphQl(7L, "BUYER").document("mutation($id: ID!) { markNotificationRead(id: $id) { id } }")
                .variable("id", bobs.getId().toString()).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.NOT_FOUND);
        assertThat(repository.findById(bobs.getId()).orElseThrow().isRead()).isFalse();
    }

    @Test
    void withoutIdentityHeadersIsUnauthorized() {
        graphQl(null, null).document(LIST).execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.UNAUTHORIZED);
    }

    private Notification save(Long userId, String key, String createdAt) {
        return repository.save(new Notification(userId, NotificationType.OUTBID, 9L, "msg " + key,
                userId + ":" + key, Instant.parse(createdAt)));
    }
}
