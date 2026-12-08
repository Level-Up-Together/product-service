package io.pinkspider.leveluptogethermvp.notificationservice.application;

import static io.pinkspider.global.test.TestReflectionUtils.setId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.client.json.gson.GsonFactory;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import com.google.firebase.messaging.TopicManagementResponse;
import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.PushMessageRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken.DeviceType;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.DeviceTokenRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FcmPushServiceTest {

    @Mock private FirebaseMessaging firebaseMessaging;

    @Mock private DeviceTokenRepository deviceTokenRepository;

    @Mock private NotificationRepository notificationRepository;

    @Mock private PushMetrics pushMetrics;

    @InjectMocks private FcmPushService fcmPushService;

    /** FCM 메시지의 iOS aps.badge — Message 는 게터가 없어 FCM 이 보내는 JSON 으로 읽는다. 없으면 null. */
    static Integer apsBadge(Message message) throws Exception {
        String json = GsonFactory.getDefaultInstance().toString(message);
        JsonNode badge = new ObjectMapper().readTree(json).path("apns").path("payload").path("aps");
        return badge.has("badge") ? badge.get("badge").asInt() : null;
    }

    private static NotificationRepository.UserUnreadCount unreadRow(String userId, long count) {
        return new NotificationRepository.UserUnreadCount() {
            @Override
            public String getUserId() {
                return userId;
            }

            @Override
            public long getUnreadCount() {
                return count;
            }
        };
    }

    private String testUserId;
    private DeviceToken testDeviceToken;
    private PushMessageRequest testRequest;

    @BeforeEach
    void setUp() {
        testUserId = "test-user-id";

        testDeviceToken =
                DeviceToken.builder()
                        .userId(testUserId)
                        .fcmToken("test-fcm-token")
                        .deviceType(DeviceType.ANDROID)
                        .isActive(true)
                        .build();
        setId(testDeviceToken, 1L);

        testRequest = PushMessageRequest.of("테스트 알림", "테스트 메시지 내용", Map.of("type", "TEST"));
    }

    @Nested
    @DisplayName("단일 사용자 푸시 전송 테스트")
    class SendToUserTest {

        @Test
        @DisplayName("활성 토큰이 있으면 푸시를 전송한다")
        void sendToUser_success() throws FirebaseMessagingException {
            // given
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken));
            when(firebaseMessaging.send(any(Message.class)))
                    .thenReturn("projects/test/messages/12345");

            when(notificationRepository.countUnreadByUserId(testUserId)).thenReturn(3);

            // when
            fcmPushService.sendToUser(testUserId, testRequest);

            // then
            verify(firebaseMessaging).send(any(Message.class));
            // LUT-891: 카운터 +1 이 아니라 미읽음 수로 맞춘다
            assertThat(testDeviceToken.getBadgeCount()).isEqualTo(3);
            verify(pushMetrics).fcmSent(1);
        }

        @Test
        @DisplayName("LUT-891: iOS aps.badge 는 카운터 +1 이 아니라 알림 미읽음 수(summary unread_count)다")
        void sendToUser_iosBadgeIsUnreadCount() throws Exception {
            // given — 카운터는 어긋나 있다(예전 방식이면 5+1=6 이 실렸다)
            DeviceToken iosToken =
                    DeviceToken.builder()
                            .userId(testUserId)
                            .fcmToken("ios-fcm-token")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .badgeCount(5)
                            .build();
            setId(iosToken, 2L);
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(iosToken));
            when(notificationRepository.countUnreadByUserId(testUserId)).thenReturn(2);
            when(firebaseMessaging.send(any(Message.class))).thenReturn("ok");

            // when
            fcmPushService.sendToUser(testUserId, testRequest);

            // then
            ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
            verify(firebaseMessaging).send(captor.capture());
            assertThat(apsBadge(captor.getValue())).isEqualTo(2);
            assertThat(iosToken.getBadgeCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("LUT-891: 알림 행 없이 나가는 푸시(미읽음 0)는 아이콘 숫자를 올리지 않는다 — aps.badge 0")
        void sendToUser_pushWithoutNotificationRow_doesNotRaiseBadge() throws Exception {
            DeviceToken iosToken =
                    DeviceToken.builder()
                            .userId(testUserId)
                            .fcmToken("ios-fcm-token")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .badgeCount(1)
                            .build();
            setId(iosToken, 2L);
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(iosToken));
            when(notificationRepository.countUnreadByUserId(testUserId)).thenReturn(0);
            when(firebaseMessaging.send(any(Message.class))).thenReturn("ok");

            fcmPushService.sendToUser(testUserId, PushMessageRequest.of("테스트 알림", "본문"));

            ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
            verify(firebaseMessaging).send(captor.capture());
            assertThat(apsBadge(captor.getValue())).isZero();
            assertThat(iosToken.getBadgeCount()).isZero();
        }

        @Test
        @DisplayName("Firebase 가 없으면 아무것도 하지 않는다 (미읽음도 세지 않음)")
        void sendToUser_firebaseMissing_skips() {
            FcmPushService withoutFirebase =
                    new FcmPushService(
                            null, deviceTokenRepository, notificationRepository, pushMetrics);

            withoutFirebase.sendToUser(testUserId, testRequest);

            verify(deviceTokenRepository, never()).findByUserIdAndIsActiveTrue(any());
            verify(notificationRepository, never()).countUnreadByUserId(any());
        }

        @Test
        @DisplayName("활성 토큰이 없으면 푸시를 전송하지 않는다")
        void sendToUser_noActiveTokens() throws FirebaseMessagingException {
            // given
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of());

            // when
            fcmPushService.sendToUser(testUserId, testRequest);

            // then
            verify(firebaseMessaging, never()).send(any());
        }

        @Test
        @DisplayName("여러 토큰이 있으면 모든 토큰에 전송한다")
        void sendToUser_multipleTokens() throws FirebaseMessagingException {
            // given
            DeviceToken secondToken =
                    DeviceToken.builder()
                            .userId(testUserId)
                            .fcmToken("second-fcm-token")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .build();
            setId(secondToken, 2L);

            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken, secondToken));
            when(firebaseMessaging.send(any(Message.class)))
                    .thenReturn("projects/test/messages/12345");

            // when
            fcmPushService.sendToUser(testUserId, testRequest);

            // then
            verify(firebaseMessaging, times(2)).send(any(Message.class));
        }
    }

    @Nested
    @DisplayName("배지 카운트 업데이트 push 테스트 (LUT-291)")
    class SendBadgeUpdateTest {

        @Test
        @DisplayName("iOS 토큰에 badge-only push를 전송한다")
        void sendBadgeUpdate_iosToken_sends() throws FirebaseMessagingException {
            // given
            DeviceToken iosToken =
                    DeviceToken.builder()
                            .userId(testUserId)
                            .fcmToken("ios-fcm-token")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .build();
            setId(iosToken, 2L);

            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(iosToken));
            when(firebaseMessaging.send(any(Message.class)))
                    .thenReturn("projects/test/messages/12345");

            // when
            fcmPushService.sendBadgeUpdate(testUserId, 0);

            // then
            verify(firebaseMessaging).send(any(Message.class));
        }

        @Test
        @DisplayName("Android 토큰만 있으면 전송하지 않는다 (iOS 전용)")
        void sendBadgeUpdate_androidOnly_skips() throws FirebaseMessagingException {
            // given (testDeviceToken은 ANDROID)
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken));

            // when
            fcmPushService.sendBadgeUpdate(testUserId, 0);

            // then
            verify(firebaseMessaging, never()).send(any());
        }

        @Test
        @DisplayName("iOS/Android 혼재 시 iOS 토큰에만 전송한다")
        void sendBadgeUpdate_mixedTokens_sendsToIosOnly() throws Exception {
            // given
            DeviceToken iosToken =
                    DeviceToken.builder()
                            .userId(testUserId)
                            .fcmToken("ios-fcm-token")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .build();
            setId(iosToken, 2L);

            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken, iosToken));
            when(firebaseMessaging.send(any(Message.class)))
                    .thenReturn("projects/test/messages/12345");

            // when
            fcmPushService.sendBadgeUpdate(testUserId, 3);

            // then
            ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
            verify(firebaseMessaging, times(1)).send(captor.capture());
            assertThat(apsBadge(captor.getValue())).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("다중 사용자 푸시 전송 테스트")
    class SendToUsersTest {

        @Test
        @DisplayName("여러 사용자에게 푸시를 전송한다")
        void sendToUsers_success() throws FirebaseMessagingException {
            // given
            String secondUserId = "second-user-id";
            DeviceToken secondUserToken =
                    DeviceToken.builder()
                            .userId(secondUserId)
                            .fcmToken("second-user-token")
                            .deviceType(DeviceType.ANDROID)
                            .isActive(true)
                            .build();
            setId(secondUserToken, 2L);

            List<String> userIds = List.of(testUserId, secondUserId);

            // sendToUsers uses findActiveTokensByUserIds and sendEach (batch)
            when(deviceTokenRepository.findActiveTokensByUserIds(userIds))
                    .thenReturn(List.of(testDeviceToken, secondUserToken));

            BatchResponse batchResponse = org.mockito.Mockito.mock(BatchResponse.class);
            when(batchResponse.getSuccessCount()).thenReturn(2);
            when(batchResponse.getFailureCount()).thenReturn(0);
            when(batchResponse.getResponses()).thenReturn(List.of());
            when(firebaseMessaging.sendEach(any())).thenReturn(batchResponse);
            when(notificationRepository.countUnreadByUserIds(any()))
                    .thenReturn(List.of(unreadRow(testUserId, 4)));

            // when
            fcmPushService.sendToUsers(userIds, testRequest);

            // then
            verify(firebaseMessaging).sendEach(any());
            // LUT-891: 유저마다 자기 미읽음 수 — 미읽음이 없는 유저(결과에 없음)는 0
            assertThat(testDeviceToken.getBadgeCount()).isEqualTo(4);
            assertThat(secondUserToken.getBadgeCount()).isZero();
            verify(pushMetrics).fcmSent(2);
        }

        @Test
        @DisplayName("LUT-891: iOS 메시지마다 그 유저의 미읽음 수를 싣고, 미읽음은 한 번의 쿼리로 센다")
        @SuppressWarnings("unchecked")
        void sendToUsers_perUserBadge_singleCountQuery() throws Exception {
            String secondUserId = "second-user-id";
            DeviceToken iosA =
                    DeviceToken.builder()
                            .userId(testUserId)
                            .fcmToken("ios-a")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .build();
            DeviceToken iosB =
                    DeviceToken.builder()
                            .userId(secondUserId)
                            .fcmToken("ios-b")
                            .deviceType(DeviceType.IOS)
                            .isActive(true)
                            .badgeCount(9)
                            .build();
            List<String> userIds = List.of(testUserId, secondUserId);
            when(deviceTokenRepository.findActiveTokensByUserIds(userIds))
                    .thenReturn(List.of(iosA, iosB));
            when(notificationRepository.countUnreadByUserIds(any()))
                    .thenReturn(List.of(unreadRow(testUserId, 1), unreadRow(secondUserId, 7)));
            BatchResponse batchResponse = org.mockito.Mockito.mock(BatchResponse.class);
            when(batchResponse.getResponses()).thenReturn(List.of());
            when(firebaseMessaging.sendEach(any())).thenReturn(batchResponse);

            fcmPushService.sendToUsers(userIds, testRequest);

            ArgumentCaptor<java.util.Collection<String>> idsCaptor =
                    ArgumentCaptor.forClass(java.util.Collection.class);
            verify(notificationRepository, times(1)).countUnreadByUserIds(idsCaptor.capture());
            assertThat(idsCaptor.getValue()).containsExactlyInAnyOrder(testUserId, secondUserId);
            verify(notificationRepository, never()).countUnreadByUserId(any());

            ArgumentCaptor<List<Message>> messagesCaptor = ArgumentCaptor.forClass(List.class);
            verify(firebaseMessaging).sendEach(messagesCaptor.capture());
            assertThat(apsBadge(messagesCaptor.getValue().get(0))).isEqualTo(1);
            assertThat(apsBadge(messagesCaptor.getValue().get(1))).isEqualTo(7);
            assertThat(iosB.getBadgeCount()).isEqualTo(7);
        }

        @Test
        @DisplayName("활성 토큰이 없으면 푸시를 전송하지 않는다")
        void sendToUsers_noActiveTokens() throws FirebaseMessagingException {
            // given
            List<String> userIds = List.of(testUserId, "other-user");
            when(deviceTokenRepository.findActiveTokensByUserIds(userIds)).thenReturn(List.of());

            // when
            fcmPushService.sendToUsers(userIds, testRequest);

            // then
            verify(firebaseMessaging, never()).sendEach(any());
        }
    }

    @Nested
    @DisplayName("토픽 푸시 전송 테스트")
    class SendToTopicTest {

        @Test
        @DisplayName("토픽으로 푸시를 전송한다 — 인앱 알림 행이 없어 aps.badge 를 싣지 않는다 (LUT-891)")
        void sendToTopic_success() throws Exception {
            // given
            String topic = "guild-123";
            when(firebaseMessaging.send(any(Message.class)))
                    .thenReturn("projects/test/messages/12345");

            // when
            fcmPushService.sendToTopic(topic, testRequest);

            // then
            ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
            verify(firebaseMessaging).send(captor.capture());
            assertThat(apsBadge(captor.getValue())).isNull();
            verify(notificationRepository, never()).countUnreadByUserId(any());
            verify(pushMetrics).fcmSent(1);
        }

        @Test
        @DisplayName("푸시 전송 실패시 예외를 로깅하고 계속 진행한다")
        void sendToTopic_failure_logsError() throws FirebaseMessagingException {
            // given
            String topic = "guild-123";
            FirebaseMessagingException mockException =
                    org.mockito.Mockito.mock(FirebaseMessagingException.class);
            when(mockException.getMessage()).thenReturn("FCM 전송 실패");
            when(firebaseMessaging.send(any(Message.class))).thenThrow(mockException);

            // when & then - FirebaseMessagingException is caught internally, not rethrown
            assertThatCode(() -> fcmPushService.sendToTopic(topic, testRequest))
                    .doesNotThrowAnyException();
            // LUT-931: 오류 코드를 모르면 UNKNOWN 라벨
            verify(pushMetrics).fcmFailed(PushMetrics.UNKNOWN_CODE);
        }
    }

    @Nested
    @DisplayName("토픽 구독 테스트")
    class TopicSubscriptionTest {

        @Test
        @DisplayName("토픽을 구독한다")
        void subscribeToTopic_success() throws FirebaseMessagingException {
            // given
            String topic = "guild-123";
            TopicManagementResponse response =
                    org.mockito.Mockito.mock(TopicManagementResponse.class);
            when(response.getSuccessCount()).thenReturn(1);

            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken));
            when(firebaseMessaging.subscribeToTopic(any(), any())).thenReturn(response);

            // when
            fcmPushService.subscribeToTopic(testUserId, topic);

            // then
            verify(firebaseMessaging).subscribeToTopic(any(), any());
        }

        @Test
        @DisplayName("토큰이 없으면 구독하지 않는다")
        void subscribeToTopic_noTokens() throws FirebaseMessagingException {
            // given
            String topic = "guild-123";
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of());

            // when
            fcmPushService.subscribeToTopic(testUserId, topic);

            // then
            verify(firebaseMessaging, never()).subscribeToTopic(any(), any());
        }

        @Test
        @DisplayName("토픽 구독을 해제한다")
        void unsubscribeFromTopic_success() throws FirebaseMessagingException {
            // given
            String topic = "guild-123";
            TopicManagementResponse response =
                    org.mockito.Mockito.mock(TopicManagementResponse.class);
            when(response.getSuccessCount()).thenReturn(1);

            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken));
            when(firebaseMessaging.unsubscribeFromTopic(any(), any())).thenReturn(response);

            // when
            fcmPushService.unsubscribeFromTopic(testUserId, topic);

            // then
            verify(firebaseMessaging).unsubscribeFromTopic(any(), any());
        }
    }

    @Nested
    @DisplayName("FCM 전송 실패 지표 (LUT-931)")
    class FcmFailureMetricsTest {

        private FirebaseMessagingException fcmError(MessagingErrorCode code) {
            FirebaseMessagingException e =
                    org.mockito.Mockito.mock(FirebaseMessagingException.class);
            when(e.getMessagingErrorCode()).thenReturn(code);
            return e;
        }

        @Test
        @DisplayName("단일 전송 실패는 오류 코드로 세고, 무효 토큰은 비활성화한다")
        void sendToUser_invalidToken_countsAndDeactivates() throws Exception {
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken));
            FirebaseMessagingException e = fcmError(MessagingErrorCode.UNREGISTERED);
            when(firebaseMessaging.send(any(Message.class))).thenThrow(e);

            fcmPushService.sendToUser(testUserId, testRequest);

            verify(pushMetrics).fcmFailed("UNREGISTERED");
            verify(pushMetrics, never()).fcmSent(1);
            assertThat(testDeviceToken.getIsActive()).isFalse();
        }

        @Test
        @DisplayName("일시 오류는 오류 코드로 세고 토큰은 그대로 둔다")
        void sendToUser_transientError_countsOnly() throws Exception {
            when(deviceTokenRepository.findByUserIdAndIsActiveTrue(testUserId))
                    .thenReturn(List.of(testDeviceToken));
            FirebaseMessagingException e = fcmError(MessagingErrorCode.INTERNAL);
            when(firebaseMessaging.send(any(Message.class))).thenThrow(e);

            fcmPushService.sendToUser(testUserId, testRequest);

            verify(pushMetrics).fcmFailed("INTERNAL");
            assertThat(testDeviceToken.getIsActive()).isTrue();
        }

        @Test
        @DisplayName("묶음 전송은 성공 건수와 실패 응답의 오류 코드를 센다 (예외 없는 실패는 코드 없음)")
        void sendToUsers_partialFailure_countsEach() throws Exception {
            DeviceToken second =
                    DeviceToken.builder()
                            .userId("u2")
                            .fcmToken("t2")
                            .deviceType(DeviceType.ANDROID)
                            .isActive(true)
                            .build();
            DeviceToken third =
                    DeviceToken.builder()
                            .userId("u3")
                            .fcmToken("t3")
                            .deviceType(DeviceType.ANDROID)
                            .isActive(true)
                            .build();
            List<String> userIds = List.of(testUserId, "u2", "u3");
            when(deviceTokenRepository.findActiveTokensByUserIds(userIds))
                    .thenReturn(List.of(testDeviceToken, second, third));
            when(notificationRepository.countUnreadByUserIds(any())).thenReturn(List.of());

            SendResponse ok = org.mockito.Mockito.mock(SendResponse.class);
            when(ok.isSuccessful()).thenReturn(true);
            SendResponse unavailable = org.mockito.Mockito.mock(SendResponse.class);
            when(unavailable.isSuccessful()).thenReturn(false);
            FirebaseMessagingException e = fcmError(MessagingErrorCode.UNAVAILABLE);
            when(unavailable.getException()).thenReturn(e);
            SendResponse noException = org.mockito.Mockito.mock(SendResponse.class);
            when(noException.isSuccessful()).thenReturn(false);
            when(noException.getException()).thenReturn(null);

            BatchResponse batch = org.mockito.Mockito.mock(BatchResponse.class);
            when(batch.getSuccessCount()).thenReturn(1);
            when(batch.getResponses()).thenReturn(List.of(ok, unavailable, noException));
            when(firebaseMessaging.sendEach(any())).thenReturn(batch);

            fcmPushService.sendToUsers(userIds, testRequest);

            verify(pushMetrics).fcmSent(1);
            verify(pushMetrics).fcmFailed("UNAVAILABLE");
            verify(pushMetrics).fcmFailed(null);
            assertThat(second.getIsActive()).isTrue();
        }

        @Test
        @DisplayName("묶음 전송 자체가 실패하면 메시지 수만큼 실패로 센다")
        void sendToUsers_wholeBatchFailure_countsEveryMessage() throws Exception {
            DeviceToken second =
                    DeviceToken.builder()
                            .userId("u2")
                            .fcmToken("t2")
                            .deviceType(DeviceType.ANDROID)
                            .isActive(true)
                            .build();
            List<String> userIds = List.of(testUserId, "u2");
            when(deviceTokenRepository.findActiveTokensByUserIds(userIds))
                    .thenReturn(List.of(testDeviceToken, second));
            when(notificationRepository.countUnreadByUserIds(any())).thenReturn(List.of());
            FirebaseMessagingException e = fcmError(MessagingErrorCode.QUOTA_EXCEEDED);
            when(firebaseMessaging.sendEach(any())).thenThrow(e);

            fcmPushService.sendToUsers(userIds, testRequest);

            verify(pushMetrics, times(2)).fcmFailed("QUOTA_EXCEEDED");
            verify(pushMetrics, never()).fcmSent(org.mockito.ArgumentMatchers.anyInt());
        }
    }
}
