package io.pinkspider.leveluptogethermvp.notificationservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.client.json.gson.GsonFactory;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.Message;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.messaging.dto.AppPushMessageDto;
import io.pinkspider.global.messaging.producer.AppPushMessageProducer;
import io.pinkspider.leveluptogethermvp.notificationservice.application.DeviceTokenService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.FcmPushService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.PushMessageRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.DeviceToken.DeviceType;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.entity.Notification;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.DeviceTokenRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationPreferenceRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.infrastructure.NotificationRepository;
import io.pinkspider.leveluptogethermvp.notificationservice.messaging.consumer.AppPushMessageConsumer;
import io.pinkspider.leveluptogethermvp.notificationservice.realtime.NotificationRealtimePublisher;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * LUT-891: 앱 아이콘 숫자(iOS {@code aps.badge}) = 알림 summary 의 미읽음 수를 실제 트랜잭션·실제 DB(H2 notification_db)로
 * 확인한다.
 *
 * <p>핵심은 <b>커밋 순서</b>다. 푸시 컨슈머는 다른 스레드에서 미읽음 수를 센다 — 알림 행이 커밋되기 전에 스트림에 적재하면 방금 만든 알림이 숫자에서 빠진다. 단위
 * 테스트는 producer 를 mock 해 이 순서를 볼 수 없으므로, 여기서는 적재 순간(producer 호출)에 운영처럼 <b>다른 스레드</b>에서 진짜 컨슈머를 돌려
 * FCM 에 실리는 숫자를 본다. 예전 코드(트랜잭션 안에서 적재)였다면 컨슈머가 새 알림을 못 봐 숫자가 하나 모자란다. 삭제 뒤 다시 세기도 Hibernate 의 자동
 * flush 에 기대므로 여기서 실제로 돌린다.
 *
 * <p>Redis(스트림·실시간 채널)와 FCM 은 가짜다 — 테스트 프로필은 공용 Redis 를 물고 있어 진짜로 적재하면 다른 서버의 컨슈머가 가져간다.
 *
 * <p><b>가짜는 {@code @MockitoBean} 이 아니라 빈의 필드를 테스트 동안만 바꿔 끼운다.</b> {@code @MockitoBean}·{@code
 * properties} 를 쓰면 이 클래스만의 스프링 컨텍스트가 하나 더 생기는데, app 테스트 JVM(기본 힙 512MB)은 이미 컨텍스트 4개를 캐시하고 있어 5개째에서
 * GC 가 멈추다시피 했고 종료 때 Lettuce 종료가 끝나지 않아 gradle 이 1시간 넘게 멈췄다(2026-12-02). 그래서 다른 통합 테스트들과 같은 기본
 * 컨텍스트({@code @SpringBootTest} + {@code test} 프로필)를 그대로 쓰고, 끝나면 원래 빈으로 되돌린다. 만든 행도 끝에 지운다. 아이콘 맞추기
 * 푸시의 지연은 기본값(3초) 그대로라 그 테스트는 기다린다.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("푸시 아이콘 숫자 = 미읽음 수 통합 테스트 (LUT-891)")
class NotificationPushBadgeIntegrationTest {

    private static final String USER = "lut891-user";
    private static final String OTHER = "lut891-other";
    private static final String USER_TOKEN = "lut891-user-ios";
    private static final String OTHER_TOKEN = "lut891-other-ios";

    private final AppPushMessageProducer appPushMessageProducer =
            mock(AppPushMessageProducer.class);
    private final NotificationRealtimePublisher realtimePublisher =
            mock(NotificationRealtimePublisher.class);
    private final FirebaseMessaging firebaseMessaging = mock(FirebaseMessaging.class);

    /** 테스트 동안 바꿔 끼운 빈 필드 — 끝나면 원래 값으로 되돌린다 */
    private final List<Runnable> restores = new ArrayList<>();

    @Autowired private NotificationService notificationService;
    @Autowired private DeviceTokenService deviceTokenService;
    @Autowired private FcmPushService fcmPushService;
    @Autowired private AppPushMessageConsumer appPushMessageConsumer;
    @Autowired private ObjectMapper objectMapper;

    @Autowired private NotificationRepository notificationRepository;
    @Autowired private DeviceTokenRepository deviceTokenRepository;
    @Autowired private NotificationPreferenceRepository preferenceRepository;

    @Autowired
    @Qualifier("notificationTransactionManager")
    private PlatformTransactionManager notificationTransactionManager;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() throws Exception {
        Object notificationTarget = AopTestUtils.getTargetObject(notificationService);
        swapField(notificationTarget, "appPushMessageProducer", appPushMessageProducer);
        swapField(notificationTarget, "realtimePublisher", realtimePublisher);
        swapField(
                AopTestUtils.getTargetObject(fcmPushService),
                "firebaseMessaging",
                firebaseMessaging);

        tx = new TransactionTemplate(notificationTransactionManager);
        saveIosToken(USER, USER_TOKEN, 0);
        when(firebaseMessaging.send(any(Message.class))).thenReturn("ok");
    }

    @AfterEach
    void cleanUp() {
        try {
            tx.executeWithoutResult(
                    status -> {
                        notificationRepository.deleteAll(
                                notificationRepository.findAll().stream()
                                        .filter(n -> n.getUserId().startsWith("lut891-"))
                                        .toList());
                        deviceTokenRepository.deleteByUserId(USER);
                        deviceTokenRepository.deleteByUserId(OTHER);
                        preferenceRepository
                                .findByUserId(USER)
                                .ifPresent(preferenceRepository::delete);
                    });
        } finally {
            restores.forEach(Runnable::run);
            restores.clear();
        }
    }

    private void swapField(Object target, String field, Object fake) {
        Object original = ReflectionTestUtils.getField(target, field);
        ReflectionTestUtils.setField(target, field, fake);
        restores.add(() -> ReflectionTestUtils.setField(target, field, original));
    }

    @Test
    @DisplayName("새 알림 푸시의 아이콘 숫자에 그 알림이 들어간다 — 적재가 커밋 뒤라 다른 스레드의 컨슈머가 이미 본다")
    void newNotificationIsCountedInPushBadge() throws Exception {
        saveUnread(USER, "FRIEND_REQUEST", 1L); // 이미 미읽음 1
        // 운영의 스트림 컨슈머처럼 다른 스레드(다른 커넥션)에서 진짜 컨슈머를 돌린다
        doAnswer(
                        invocation -> {
                            String payload =
                                    objectMapper.writeValueAsString(
                                            (AppPushMessageDto) invocation.getArgument(0));
                            CompletableFuture.runAsync(
                                            () ->
                                                    appPushMessageConsumer.onMessage(
                                                            MapRecord.create(
                                                                    "stream:app-push",
                                                                    Map.of("payload", payload))))
                                    .get(10, TimeUnit.SECONDS);
                            return null;
                        })
                .when(appPushMessageProducer)
                .sendMessage(any());

        notificationService.createNotification(
                USER, NotificationType.CONTENT_REPORTED, "신고 알림", "본문");

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging).send(captor.capture());
        assertThat(apsBadge(captor.getValue())).isEqualTo(2);
        assertThat(badgeCountOf(USER_TOKEN)).isEqualTo(2);
        assertThat(
                        notificationRepository.findAll().stream()
                                .filter(n -> USER.equals(n.getUserId()))
                                .filter(
                                        n ->
                                                n.getNotificationType()
                                                        == NotificationType.CONTENT_REPORTED)
                                .findFirst()
                                .orElseThrow()
                                .getIsPushed())
                .isTrue();
    }

    @Test
    @DisplayName("커밋 뒤 스트림 적재가 실패하면 미리 해 둔 is_pushed 마킹이 새 트랜잭션으로 되돌려진다")
    void enqueueFailureAfterCommitRevertsPushMark() {
        doThrow(new IllegalStateException("stream down"))
                .when(appPushMessageProducer)
                .sendMessage(any());

        notificationService.createNotification(
                USER, NotificationType.CONTENT_REPORTED, "신고 알림", "본문");

        Notification saved =
                tx.execute(
                        status ->
                                notificationRepository.findAll().stream()
                                        .filter(n -> USER.equals(n.getUserId()))
                                        .findFirst()
                                        .orElseThrow());
        assertThat(saved.getIsPushed()).isFalse();
        assertThat(saved.getPushedAt()).isNull();
    }

    @Test
    @DisplayName("알림 행 없이 나가는 테스트 푸시는 아이콘 숫자를 올리지 않는다")
    void pushWithoutNotificationRowDoesNotRaiseBadge() throws Exception {
        saveUnread(USER, "FRIEND_REQUEST", 1L);

        fcmPushService.sendToUser(USER, PushMessageRequest.of("테스트 알림", "본문"));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging).send(captor.capture());
        assertThat(apsBadge(captor.getValue())).isEqualTo(1);
    }

    @Test
    @DisplayName("미읽음 알림을 지우면 남은 미읽음 수로 badge-only 푸시가 나간다")
    void deletingUnreadNotificationSyncsBadge() throws Exception {
        Long first = saveUnread(USER, "FRIEND_REQUEST", 1L);
        saveUnread(USER, "FRIEND_REQUEST", 2L);

        notificationService.deleteNotification(USER, first);

        // LUT-949: badge-only 푸시는 커밋 뒤 다른 스레드에서 나간다
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging, timeout(10_000)).send(captor.capture());
        assertThat(apsBadge(captor.getValue())).isEqualTo(1);
        assertThat(badgeCountOf(USER_TOKEN)).isEqualTo(1);
    }

    @Test
    @DisplayName("LUT-949: 삭제 응답은 badge-only 푸시를 기다리지 않는다 — FCM 이 멈춰 있어도 삭제는 먼저 끝나고 커밋돼 있다")
    void deleteDoesNotWaitForBadgePush() throws Exception {
        Long first = saveUnread(USER, "FRIEND_REQUEST", 1L);
        saveUnread(USER, "FRIEND_REQUEST", 2L);
        CountDownLatch fcmStarted = new CountDownLatch(1);
        CountDownLatch releaseFcm = new CountDownLatch(1);
        when(firebaseMessaging.send(any(Message.class)))
                .thenAnswer(
                        invocation -> {
                            fcmStarted.countDown();
                            releaseFcm.await(10, TimeUnit.SECONDS);
                            return "ok";
                        });

        try {
            // 예전 코드(트랜잭션 안에서 FCM 동기 호출)라면 FCM 이 풀릴 때까지 여기서 멈춘다
            CompletableFuture.runAsync(() -> notificationService.deleteNotification(USER, first))
                    .get(5, TimeUnit.SECONDS);

            assertThat(fcmStarted.await(10, TimeUnit.SECONDS)).isTrue();
            // FCM 이 아직 멈춰 있는 동안에도 삭제는 이미 커밋돼 다른 트랜잭션에서 보인다
            assertThat(notificationsOf(USER)).isEqualTo(1);
        } finally {
            releaseFcm.countDown();
        }
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging, timeout(10_000)).send(captor.capture());
        assertThat(apsBadge(captor.getValue())).isEqualTo(1);
    }

    @Test
    @DisplayName("LUT-949: 같은 알림을 두 번 지워도 오류가 없고, 두 번째는 아이콘 숫자를 다시 맞추지 않는다")
    void deletingSameNotificationTwiceSucceeds() throws Exception {
        Long first = saveUnread(USER, "FRIEND_REQUEST", 1L);
        saveUnread(USER, "FRIEND_REQUEST", 2L);

        notificationService.deleteNotification(USER, first);
        verify(firebaseMessaging, timeout(10_000)).send(any(Message.class));

        assertThatCode(() -> notificationService.deleteNotification(USER, first))
                .doesNotThrowAnyException();

        assertThat(notificationsOf(USER)).isEqualTo(1);
        // 두 번째 삭제는 푸시를 더 보내지 않는다 (잠시 기다려도 1번 그대로)
        verify(firebaseMessaging, after(500).times(1)).send(any(Message.class));
    }

    @Test
    @DisplayName("LUT-929: 전체 삭제는 내 알림만 모두 지우고(읽은 것 포함) 아이콘 숫자를 0 으로 맞춘다 — 다른 유저 알림·숫자는 그대로")
    void deleteAllRemovesOnlyMyNotificationsAndSyncsBadge() throws Exception {
        saveIosToken(OTHER, OTHER_TOKEN, 1);
        Long read = saveUnread(USER, "FRIEND_REQUEST", 1L);
        saveUnread(USER, "FRIEND_REQUEST", 2L);
        saveUnread(USER, "LUT891_REF", 3L);
        saveUnread(OTHER, "FRIEND_REQUEST", 4L);
        tx.executeWithoutResult(
                status -> notificationRepository.findById(read).orElseThrow().markAsRead());

        int deleted = notificationService.deleteAllNotifications(USER);

        assertThat(deleted).isEqualTo(3);
        assertThat(notificationsOf(USER)).isZero();
        assertThat(notificationsOf(OTHER)).isEqualTo(1);
        // badge-only 푸시는 나에게만, 남은 미읽음 수(0)로 (LUT-949: 커밋 뒤 다른 스레드)
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging, timeout(10_000)).send(captor.capture());
        assertThat(tokenOf(captor.getValue())).isEqualTo(USER_TOKEN);
        assertThat(apsBadge(captor.getValue())).isZero();
        assertThat(badgeCountOf(USER_TOKEN)).isZero();
        assertThat(badgeCountOf(OTHER_TOKEN)).isEqualTo(1);
    }

    @Test
    @DisplayName("LUT-929: 읽은 알림만 있을 때 전체 삭제는 지우기만 하고 badge-only 푸시를 보내지 않는다")
    void deleteAllWithOnlyReadNotificationsSendsNoBadgePush() throws Exception {
        Long first = saveUnread(USER, "FRIEND_REQUEST", 1L);
        Long second = saveUnread(USER, "FRIEND_REQUEST", 2L);
        tx.executeWithoutResult(
                status -> {
                    notificationRepository.findById(first).orElseThrow().markAsRead();
                    notificationRepository.findById(second).orElseThrow().markAsRead();
                });

        int deleted = notificationService.deleteAllNotifications(USER);

        assertThat(deleted).isEqualTo(2);
        assertThat(notificationsOf(USER)).isZero();
        verify(firebaseMessaging, never()).send(any(Message.class));
    }

    @Test
    @DisplayName("참조 삭제는 미읽음을 가진 유저마다 각자의 남은 수로 맞춘다")
    void deleteByReferenceSyncsEachOwner() throws Exception {
        saveIosToken(OTHER, OTHER_TOKEN, 0);
        saveUnread(USER, "LUT891_REF", 77L);
        saveUnread(OTHER, "LUT891_REF", 77L);
        saveUnread(OTHER, "FRIEND_REQUEST", 3L);

        int deleted = notificationService.deleteByReference("LUT891_REF", 77L);

        assertThat(deleted).isEqualTo(2);
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging, timeout(10_000).times(2)).send(captor.capture());
        Map<String, Integer> badgeByToken = new HashMap<>();
        for (Message message : captor.getAllValues()) {
            badgeByToken.put(tokenOf(message), apsBadge(message));
        }
        assertThat(badgeByToken).containsEntry(USER_TOKEN, 0).containsEntry(OTHER_TOKEN, 1);
    }

    @Test
    @DisplayName("여러 유저 푸시는 유저마다 자기 미읽음 수를 싣는다 (한 번에 묶어 센다)")
    void sendToUsersUsesEachUsersUnreadCount() throws Exception {
        saveIosToken(OTHER, OTHER_TOKEN, 0);
        saveUnread(OTHER, "FRIEND_REQUEST", 1L);
        saveUnread(OTHER, "FRIEND_REQUEST", 2L);
        BatchResponse batchResponse = mock(BatchResponse.class);
        when(batchResponse.getResponses()).thenReturn(List.of());
        when(firebaseMessaging.sendEach(any())).thenReturn(batchResponse);

        fcmPushService.sendToUsers(List.of(USER, OTHER), PushMessageRequest.of("제목", "본문"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Message>> captor = ArgumentCaptor.forClass(List.class);
        verify(firebaseMessaging).sendEach(captor.capture());
        Map<String, Integer> badgeByToken = new HashMap<>();
        for (Message message : captor.getValue()) {
            badgeByToken.put(tokenOf(message), apsBadge(message));
        }
        assertThat(badgeByToken).containsEntry(USER_TOKEN, 0).containsEntry(OTHER_TOKEN, 2);
    }

    @Test
    @DisplayName("badge/reset 은 0 이 아니라 실제 미읽음 수로 맞추고, 같은 수의 badge-only 푸시를 응답 뒤 보낸다")
    void resetAlignsToUnreadCount() throws Exception {
        tx.executeWithoutResult(
                status ->
                        deviceTokenRepository
                                .findByFcmToken(USER_TOKEN)
                                .orElseThrow()
                                .syncBadgeCount(9));
        saveUnread(USER, "FRIEND_REQUEST", 1L);
        saveUnread(USER, "FRIEND_REQUEST", 2L);

        deviceTokenService.resetBadgeCount(USER);

        assertThat(badgeCountOf(USER_TOKEN)).isEqualTo(2);
        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(firebaseMessaging, timeout(10_000)).send(captor.capture());
        assertThat(apsBadge(captor.getValue())).isEqualTo(2);
    }

    private void saveIosToken(String userId, String fcmToken, int badgeCount) {
        tx.executeWithoutResult(
                status ->
                        deviceTokenRepository.save(
                                DeviceToken.builder()
                                        .userId(userId)
                                        .fcmToken(fcmToken)
                                        .deviceType(DeviceType.IOS)
                                        .isActive(true)
                                        .badgeCount(badgeCount)
                                        .build()));
    }

    private Long saveUnread(String userId, String referenceType, Long referenceId) {
        return tx.execute(
                status ->
                        notificationRepository
                                .save(
                                        Notification.builder()
                                                .userId(userId)
                                                .notificationType(NotificationType.FRIEND_REQUEST)
                                                .title("알림")
                                                .message("본문")
                                                .referenceType(referenceType)
                                                .referenceId(referenceId)
                                                .build())
                                .getId());
    }

    private long notificationsOf(String userId) {
        return tx.execute(
                status ->
                        notificationRepository.findAll().stream()
                                .filter(n -> n.getUserId().equals(userId))
                                .count());
    }

    private int badgeCountOf(String fcmToken) {
        return tx.execute(
                status ->
                        deviceTokenRepository
                                .findByFcmToken(fcmToken)
                                .orElseThrow()
                                .getBadgeCount());
    }

    /** FCM 메시지 JSON 에서 iOS aps.badge (없으면 null) */
    private static Integer apsBadge(Message message) throws Exception {
        JsonNode aps = messageJson(message).path("apns").path("payload").path("aps");
        return aps.has("badge") ? aps.get("badge").asInt() : null;
    }

    private static String tokenOf(Message message) throws Exception {
        return messageJson(message).path("token").asText();
    }

    private static JsonNode messageJson(Message message) throws Exception {
        return new ObjectMapper().readTree(GsonFactory.getDefaultInstance().toString(message));
    }
}
