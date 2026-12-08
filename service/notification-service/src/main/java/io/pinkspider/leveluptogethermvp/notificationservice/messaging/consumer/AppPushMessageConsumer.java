package io.pinkspider.leveluptogethermvp.notificationservice.messaging.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.pinkspider.global.enums.NotificationType;
import io.pinkspider.global.messaging.PushMetrics;
import io.pinkspider.global.messaging.dto.AppPushMessageDto;
import io.pinkspider.leveluptogethermvp.notificationservice.application.FcmPushService;
import io.pinkspider.leveluptogethermvp.notificationservice.application.NotificationService;
import io.pinkspider.leveluptogethermvp.notificationservice.domain.dto.PushMessageRequest;
import io.pinkspider.leveluptogethermvp.notificationservice.messaging.AppPushStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;

/**
 * 푸시 알림 Redis Stream Consumer Redis Stream 메시지를 받아서 FCM으로 실제 푸시 알림 전송 + 일부 타입은 in-app 알림 DB에도 저장.
 *
 * <p>LUT-932: 받은 메시지는 처리가 끝난 뒤에 확인(XACK)한다. 예전엔 받는 순간 확인(auto-ack, XREADGROUP NOACK)이라 처리 중 서버가
 * 재시작·배포되면 그 푸시를 잃었다. 지금은 일시 실패(DB 오류 등 예외)만 확인하지 않고 남겨 {@link PushStreamRecovery} 가 다시 처리한다. 다시 해도
 * 소용없는 메시지(payload 없음·형식 오류·대상 없음)와 적재 뒤 {@link #STALE_AFTER} 가 지난 메시지는 확인하고 끝낸다 — 늦은 푸시가 한꺼번에 나가지
 * 않게(QA-224). FCM 전송 실패는 {@code FcmPushService} 가 토큰별로 삼키므로 다시 처리하지 않는다(메시지 하나가 기기 여러 대로 나뉘어, 통째로
 * 다시 보내면 이미 받은 기기에 또 간다).
 */
@Component
@Slf4j
public class AppPushMessageConsumer
        implements StreamListener<String, MapRecord<String, String, String>> {

    private static final String NOTIFICATION_TYPE_INQUIRY_REPLIED = "INQUIRY_REPLIED";

    /** LUT-932: 적재 뒤 이 시간이 지난 메시지는 보내지 않는다(메시지 ID 의 시각 = 적재 시각). */
    static final Duration STALE_AFTER = Duration.ofMinutes(10);

    /**
     * 소비 시점에 i18n 재구성이 필요한 외부(admin-service) 발행 타입. 내부(NotificationService) 발행 푸시는 발행 시점에 이미 사용자
     * locale로 포맷된 최종 텍스트라 재구성 대상이 아니다 — 재구성하면 템플릿 인자 불일치로 "{1}" 등이 그대로 노출된다 (LUT-262).
     */
    private static final Set<String> EXTERNALLY_PUBLISHED_TYPES =
            Set.of(NOTIFICATION_TYPE_INQUIRY_REPLIED);

    private final FcmPushService fcmPushService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final PushMetrics pushMetrics;
    private final StringRedisTemplate stringRedisTemplate;
    private final LongSupplier clock;

    @Autowired
    public AppPushMessageConsumer(
            FcmPushService fcmPushService,
            NotificationService notificationService,
            ObjectMapper objectMapper,
            PushMetrics pushMetrics,
            StringRedisTemplate stringRedisTemplate) {
        this(
                fcmPushService,
                notificationService,
                objectMapper,
                pushMetrics,
                stringRedisTemplate,
                System::currentTimeMillis);
    }

    AppPushMessageConsumer(
            FcmPushService fcmPushService,
            NotificationService notificationService,
            ObjectMapper objectMapper,
            PushMetrics pushMetrics,
            StringRedisTemplate stringRedisTemplate,
            LongSupplier clock) {
        this.fcmPushService = fcmPushService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
        this.pushMetrics = pushMetrics;
        this.stringRedisTemplate = stringRedisTemplate;
        this.clock = clock;
    }

    @Override
    public void onMessage(MapRecord<String, String, String> record) {
        handle(record, false);
    }

    /**
     * 메시지 1건을 처리하고, 끝났으면 확인(XACK)한다. 일시 실패면 확인하지 않고 대기 목록에 남긴다.
     *
     * @param redelivery 다시 처리({@link PushStreamRecovery})인가 — 그러면 외부 발행 타입의 in-app 저장을 다시 하지 않는다(첫
     *     처리 때 이미 시도했다. 다시 하면 같은 알림 행이 두 번 생긴다)
     */
    public void handle(MapRecord<String, String, String> record, boolean redelivery) {
        if (process(record, redelivery)) {
            acknowledge(record);
        }
    }

    /** 처리 결과 — true = 끝(확인), false = 다시 처리 대상으로 남김 */
    private boolean process(MapRecord<String, String, String> record, boolean redelivery) {
        if (isStale(record)) {
            log.warn("적재 뒤 {}분이 지난 푸시는 보내지 않음: id={}", STALE_AFTER.toMinutes(), record.getId());
            pushMetrics.consumed(PushMetrics.CONSUMED_STALE);
            return true;
        }
        String payload = record.getValue().get("payload");
        if (payload == null) {
            log.warn("Redis Stream 메시지 payload가 null: id={}", record.getId());
            pushMetrics.consumed(PushMetrics.CONSUMED_SKIPPED);
            return true;
        }
        AppPushMessageDto message;
        try {
            message = objectMapper.readValue(payload, AppPushMessageDto.class);
        } catch (Exception e) {
            log.error("푸시 메시지 형식 오류 — 다시 처리하지 않음: record={}", record.getId(), e);
            pushMetrics.consumed(PushMetrics.CONSUMED_FAILED);
            return true;
        }
        try {
            log.info("Redis Stream 메시지 수신: id={}, message={}", record.getId(), message);

            if (!redelivery) {
                handleExternalNotificationType(message);
            }

            String[] localizedText = localizePushTextIfNeeded(message);
            String title = localizedText != null ? localizedText[0] : message.getTitle();
            String body = localizedText != null ? localizedText[1] : message.getBody();

            PushMessageRequest pushRequest =
                    PushMessageRequest.full(
                            title,
                            body,
                            message.getImageUrl(),
                            message.getClickAction(),
                            message.getData());

            pushMetrics.consumed(
                    send(message, pushRequest)
                            ? PushMetrics.CONSUMED_SENT
                            : PushMetrics.CONSUMED_SKIPPED);
            return true;
        } catch (Exception e) {
            log.error("푸시 메시지 처리 실패 — 다시 처리 대상으로 남김: record={}", record.getId(), e);
            pushMetrics.consumed(PushMetrics.CONSUMED_RETRY);
            return false;
        }
    }

    private boolean isStale(MapRecord<String, String, String> record) {
        RecordId id = record.getId();
        if (id == null || id.shouldBeAutoGenerated()) {
            return false;
        }
        return clock.getAsLong() - id.getTimestamp() > STALE_AFTER.toMillis();
    }

    private void acknowledge(MapRecord<String, String, String> record) {
        try {
            stringRedisTemplate
                    .opsForStream()
                    .acknowledge(
                            AppPushStream.STREAM_KEY, AppPushStream.GROUP_NAME, record.getId());
        } catch (Exception e) {
            // 확인에 실패하면 대기 목록에 남아 다시 처리된다 — 같은 푸시가 한 번 더 갈 수 있다
            log.warn("푸시 메시지 확인(XACK) 실패: id={}, error={}", record.getId(), e.getMessage());
        }
    }

    /** 토픽 → 여러 유저 → 한 유저 순으로 대상을 골라 보낸다. 대상이 없으면 false. */
    private boolean send(AppPushMessageDto message, PushMessageRequest pushRequest) {
        if (message.getTopic() != null && !message.getTopic().isEmpty()) {
            fcmPushService.sendToTopic(message.getTopic(), pushRequest);
            return true;
        }

        List<String> userIds = message.getUserIds();
        if (userIds != null && !userIds.isEmpty()) {
            fcmPushService.sendToUsers(userIds, pushRequest);
            return true;
        }

        if (message.getUserId() != null && !message.getUserId().isEmpty()) {
            fcmPushService.sendToUser(message.getUserId(), pushRequest);
            return true;
        }
        return false;
    }

    /**
     * notification_type별 in-app DB 저장 등 후속 처리. NotificationService 자체 흐름(이미 in-app 저장 + push 발행 둘 다
     * 함)과는 별도로, 외부 서비스에서 stream으로 들어온 것만 여기서 처리한다.
     */
    private void handleExternalNotificationType(AppPushMessageDto message) {
        String type = message.getNotificationType();
        if (type == null) return;

        try {
            switch (type) {
                case NOTIFICATION_TYPE_INQUIRY_REPLIED -> {
                    String userId = message.getUserId();
                    Long inquiryId = parseLong(message.getData(), "inquiry_id");
                    String inquiryTitle = message.getBody();
                    if (userId != null && inquiryId != null) {
                        notificationService.saveInquiryRepliedInApp(
                                userId, inquiryId, inquiryTitle);
                    }
                }
                default -> {
                    // 그 외 type은 push 전송만 (NotificationService가 발행한 것은 이미 in-app 저장된 상태)
                }
            }
        } catch (Exception e) {
            log.error("외부 알림 type 처리 실패: type={}, error={}", type, e.getMessage(), e);
        }
    }

    /**
     * INQUIRY_REPLIED 등 외부에서 발행된 알림의 push 텍스트를 사용자 locale로 i18n 재구성. 외부 발행 타입이 아니거나
     * NotificationType이 매핑되지 않거나 단일 사용자 대상이 아니면 null 반환 (원본 사용).
     */
    private String[] localizePushTextIfNeeded(AppPushMessageDto message) {
        String typeStr = message.getNotificationType();
        String userId = message.getUserId();
        if (typeStr == null || userId == null || userId.isBlank()) return null;
        if (!EXTERNALLY_PUBLISHED_TYPES.contains(typeStr)) return null;

        NotificationType type;
        try {
            type = NotificationType.valueOf(typeStr);
        } catch (IllegalArgumentException e) {
            return null; // 알 수 없는 type은 원본 텍스트 사용
        }

        // 메시지 템플릿이 정의된 type만 i18n 재구성 대상
        if (type.getDefaultTitle() == null || type.getMessageTemplate() == null) return null;

        try {
            // INQUIRY_REPLIED의 경우 body에 inquiry_title이 들어있음 → message arg로 사용
            String[] result = notificationService.localizePushText(userId, type, message.getBody());
            log.debug("Push 텍스트 i18n 재구성: userId={}, type={}", userId, type);
            return result;
        } catch (Exception e) {
            log.warn(
                    "Push 텍스트 i18n 재구성 실패, 원본 사용: userId={}, type={}, error={}",
                    userId,
                    type,
                    e.getMessage());
            return null;
        }
    }

    private static Long parseLong(Map<String, String> data, String key) {
        if (data == null) return null;
        String value = data.get(key);
        if (value == null || value.isBlank()) return null;
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
