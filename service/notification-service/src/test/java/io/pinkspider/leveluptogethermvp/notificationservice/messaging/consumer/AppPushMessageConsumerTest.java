package io.pinkspider.leveluptogethermvp.notificationservice.messaging.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.global.messaging.dto.AppPushMessageDto;
import io.pinkspider.leveluptogethermvp.notificationservice.application.FcmPushService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.PushMessageRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.messaging.AppPushStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
@DisplayName("AppPushMessageConsumer 테스트")
class AppPushMessageConsumerTest {

    private static final String STREAM_KEY = "stream:app-push";
    private static final String USER_ID = "user-1";

    @Mock private FcmPushService fcmPushService;

    @Mock private NotificationService notificationService;

    @Mock private PushMetrics pushMetrics;

    @Mock private StringRedisTemplate stringRedisTemplate;

    @Mock private StreamOperations<String, Object, Object> streamOperations;

    private static final long NOW = 1_765_000_000_000L;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private AppPushMessageConsumer consumer;

    @BeforeEach
    @SuppressWarnings({"unchecked", "rawtypes"})
    void setUp() {
        lenient()
                .when(stringRedisTemplate.opsForStream())
                .thenReturn((StreamOperations) streamOperations);
        consumer =
                new AppPushMessageConsumer(
                        fcmPushService,
                        notificationService,
                        objectMapper,
                        pushMetrics,
                        stringRedisTemplate,
                        () -> NOW);
    }

    private MapRecord<String, String, String> toRecord(AppPushMessageDto message) throws Exception {
        String payload = objectMapper.writeValueAsString(message);
        return MapRecord.create(STREAM_KEY, Map.of("payload", payload));
    }

    @Test
    @DisplayName("내부 발행 GUILD_DM 푸시는 재현지화 없이 원본 텍스트 그대로 전송한다 (LUT-262)")
    void guildDm_internalPush_keepsOriginalText() throws Exception {
        AppPushMessageDto message =
                AppPushMessageDto.builder()
                        .userId(USER_ID)
                        .title("백루미")
                        .body("Ep")
                        .notificationType(NotificationType.GUILD_DM.name())
                        .build();

        consumer.onMessage(toRecord(message));

        verify(notificationService, never()).localizePushText(anyString(), any(), any());
        ArgumentCaptor<PushMessageRequest> captor =
                ArgumentCaptor.forClass(PushMessageRequest.class);
        verify(fcmPushService).sendToUser(eq(USER_ID), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("백루미");
        assertThat(captor.getValue().body()).isEqualTo("Ep");
        verify(pushMetrics).consumed(PushMetrics.CONSUMED_SENT);
    }

    @Test
    @DisplayName("내부 발행 FRIEND_REQUEST 푸시도 재현지화 없이 원본 텍스트 그대로 전송한다")
    void friendRequest_internalPush_keepsOriginalText() throws Exception {
        AppPushMessageDto message =
                AppPushMessageDto.builder()
                        .userId(USER_ID)
                        .title("새 친구 요청")
                        .body("백루미님이 친구 요청을 보냈습니다.")
                        .notificationType(NotificationType.FRIEND_REQUEST.name())
                        .build();

        consumer.onMessage(toRecord(message));

        verify(notificationService, never()).localizePushText(anyString(), any(), any());
        ArgumentCaptor<PushMessageRequest> captor =
                ArgumentCaptor.forClass(PushMessageRequest.class);
        verify(fcmPushService).sendToUser(eq(USER_ID), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("새 친구 요청");
        assertThat(captor.getValue().body()).isEqualTo("백루미님이 친구 요청을 보냈습니다.");
    }

    @Test
    @DisplayName("외부 발행 INQUIRY_REPLIED 푸시는 사용자 locale로 재현지화하여 전송한다")
    void inquiryReplied_externalPush_localizesText() throws Exception {
        AppPushMessageDto message =
                AppPushMessageDto.builder()
                        .userId(USER_ID)
                        .title("문의 답변이 도착했어요")
                        .body("결제 문의")
                        .notificationType("INQUIRY_REPLIED")
                        .data(Map.of("inquiry_id", "42"))
                        .build();
        when(notificationService.localizePushText(
                        USER_ID, NotificationType.INQUIRY_REPLIED, "결제 문의"))
                .thenReturn(
                        new String[] {
                            "Your inquiry has been answered", "Check the reply to 결제 문의."
                        });

        consumer.onMessage(toRecord(message));

        verify(notificationService).saveInquiryRepliedInApp(USER_ID, 42L, "결제 문의");
        ArgumentCaptor<PushMessageRequest> captor =
                ArgumentCaptor.forClass(PushMessageRequest.class);
        verify(fcmPushService).sendToUser(eq(USER_ID), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("Your inquiry has been answered");
        assertThat(captor.getValue().body()).isEqualTo("Check the reply to 결제 문의.");
    }

    @Test
    @DisplayName("알 수 없는 notification_type은 원본 텍스트 그대로 전송한다")
    void unknownType_keepsOriginalText() throws Exception {
        AppPushMessageDto message =
                AppPushMessageDto.builder()
                        .userId(USER_ID)
                        .title("제목")
                        .body("본문")
                        .notificationType("SOME_UNKNOWN_TYPE")
                        .build();

        consumer.onMessage(toRecord(message));

        verify(notificationService, never()).localizePushText(anyString(), any(), any());
        ArgumentCaptor<PushMessageRequest> captor =
                ArgumentCaptor.forClass(PushMessageRequest.class);
        verify(fcmPushService).sendToUser(eq(USER_ID), captor.capture());
        assertThat(captor.getValue().title()).isEqualTo("제목");
        assertThat(captor.getValue().body()).isEqualTo("본문");
    }

    @Test
    @DisplayName("LUT-931: payload 가 없으면 건너뛰고 skipped 로 센다")
    void nullPayload_countsSkipped() {
        consumer.onMessage(MapRecord.create(STREAM_KEY, Map.of("other", "x")));

        verify(pushMetrics).consumed(PushMetrics.CONSUMED_SKIPPED);
        verify(fcmPushService, never()).sendToUser(anyString(), any());
    }

    @Test
    @DisplayName("LUT-931: 보낼 대상(토픽·유저)이 없으면 skipped 로 센다")
    void noTarget_countsSkipped() throws Exception {
        AppPushMessageDto message = AppPushMessageDto.builder().title("t").body("b").build();

        consumer.onMessage(toRecord(message));

        verify(pushMetrics).consumed(PushMetrics.CONSUMED_SKIPPED);
    }

    @Test
    @DisplayName("LUT-931: 형식이 틀린 payload 는 failed 로 센다")
    void invalidPayload_countsFailed() {
        consumer.onMessage(MapRecord.create(STREAM_KEY, Map.of("payload", "{not json")));

        verify(pushMetrics).consumed(PushMetrics.CONSUMED_FAILED);
    }

    @Test
    @DisplayName("LUT-931: 토픽·여러 유저 대상도 sent 로 센다")
    void topicAndUsers_countSent() throws Exception {
        consumer.onMessage(toRecord(AppPushMessageDto.forTopic("guild-1", "t", "b")));
        consumer.onMessage(
                toRecord(
                        AppPushMessageDto.builder()
                                .userIds(List.of("a", "b"))
                                .title("t")
                                .body("b")
                                .build()));

        verify(fcmPushService).sendToTopic(eq("guild-1"), any());
        verify(fcmPushService).sendToUsers(eq(List.of("a", "b")), any());
        verify(pushMetrics, org.mockito.Mockito.times(2)).consumed(PushMetrics.CONSUMED_SENT);
    }

    // ---- LUT-932: 처리 뒤 확인(XACK) · 다시 처리 · 오래된 메시지 ----

    private MapRecord<String, String, String> withId(AppPushMessageDto message, long ageMillis)
            throws Exception {
        return toRecord(message).withId(RecordId.of(NOW - ageMillis, 0L));
    }

    @Test
    @DisplayName("LUT-932: 보낸 메시지는 확인(XACK)한다")
    void sent_isAcknowledged() throws Exception {
        MapRecord<String, String, String> record =
                withId(AppPushMessageDto.forUser(USER_ID, "t", "b"), 1_000);

        consumer.onMessage(record);

        verify(fcmPushService).sendToUser(eq(USER_ID), any());
        verify(streamOperations)
                .acknowledge(AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, record.getId());
    }

    @Test
    @DisplayName("LUT-932: 형식 오류·payload 없음은 다시 해도 소용없어 확인하고 끝낸다")
    void permanentFailures_areAcknowledged() {
        MapRecord<String, String, String> invalid =
                MapRecord.create(STREAM_KEY, Map.of("payload", "{not json"))
                        .withId(RecordId.of(NOW, 1L));
        MapRecord<String, String, String> empty =
                MapRecord.create(STREAM_KEY, Map.of("other", "x")).withId(RecordId.of(NOW, 2L));

        consumer.onMessage(invalid);
        consumer.onMessage(empty);

        verify(streamOperations)
                .acknowledge(AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, invalid.getId());
        verify(streamOperations)
                .acknowledge(AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, empty.getId());
    }

    @Test
    @DisplayName("LUT-932: 일시 실패(예외)는 확인하지 않고 다시 처리 대상으로 남긴다")
    void transientFailure_isLeftPending() throws Exception {
        MapRecord<String, String, String> record =
                withId(AppPushMessageDto.forUser(USER_ID, "t", "b"), 1_000);
        doThrow(new RuntimeException("DB down"))
                .when(fcmPushService)
                .sendToUser(eq(USER_ID), any());

        consumer.onMessage(record);

        verify(pushMetrics).consumed(PushMetrics.CONSUMED_RETRY);
        verify(streamOperations, never())
                .acknowledge(
                        anyString(), anyString(), org.mockito.ArgumentMatchers.<RecordId>any());
    }

    @Test
    @DisplayName("LUT-932: 적재 뒤 10분이 지난 메시지는 보내지 않고 확인한다")
    void stale_isAcknowledgedWithoutSending() throws Exception {
        MapRecord<String, String, String> record =
                withId(
                        AppPushMessageDto.forUser(USER_ID, "t", "b"),
                        AppPushMessageConsumer.STALE_AFTER.toMillis() + 1);

        consumer.onMessage(record);

        verify(fcmPushService, never()).sendToUser(anyString(), any());
        verify(pushMetrics).consumed(PushMetrics.CONSUMED_STALE);
        verify(streamOperations)
                .acknowledge(AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, record.getId());
    }

    @Test
    @DisplayName("LUT-932: 정확히 10분 된 메시지는 아직 보낸다")
    void exactlyStaleBoundary_isSent() throws Exception {
        consumer.onMessage(
                withId(
                        AppPushMessageDto.forUser(USER_ID, "t", "b"),
                        AppPushMessageConsumer.STALE_AFTER.toMillis()));

        verify(fcmPushService).sendToUser(eq(USER_ID), any());
    }

    @Test
    @DisplayName("LUT-932: 다시 처리할 때는 외부 발행 타입의 in-app 저장을 다시 하지 않는다")
    void redelivery_skipsInAppSave() throws Exception {
        AppPushMessageDto message =
                AppPushMessageDto.builder()
                        .userId(USER_ID)
                        .title("문의 답변")
                        .body("환불 문의")
                        .notificationType(NotificationType.INQUIRY_REPLIED.name())
                        .data(Map.of("inquiry_id", "42"))
                        .build();

        consumer.handle(withId(message, 70_000), true);

        verify(notificationService, never()).saveInquiryRepliedInApp(anyString(), any(), any());
        verify(fcmPushService).sendToUser(eq(USER_ID), any());
    }

    @Test
    @DisplayName("LUT-932: 첫 처리에서는 외부 발행 타입의 in-app 저장을 한다")
    void firstDelivery_savesInApp() throws Exception {
        AppPushMessageDto message =
                AppPushMessageDto.builder()
                        .userId(USER_ID)
                        .title("문의 답변")
                        .body("환불 문의")
                        .notificationType(NotificationType.INQUIRY_REPLIED.name())
                        .data(Map.of("inquiry_id", "42"))
                        .build();

        consumer.handle(withId(message, 1_000), false);

        verify(notificationService).saveInquiryRepliedInApp(USER_ID, 42L, "환불 문의");
    }

    @Test
    @DisplayName("LUT-932: 확인(XACK)이 실패해도 예외를 밖으로 내지 않는다")
    void acknowledgeFailure_isSwallowed() throws Exception {
        MapRecord<String, String, String> record =
                withId(AppPushMessageDto.forUser(USER_ID, "t", "b"), 1_000);
        when(streamOperations.acknowledge(
                        AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, record.getId()))
                .thenThrow(new RuntimeException("redis down"));

        org.assertj.core.api.Assertions.assertThatCode(() -> consumer.onMessage(record))
                .doesNotThrowAnyException();
    }
}
